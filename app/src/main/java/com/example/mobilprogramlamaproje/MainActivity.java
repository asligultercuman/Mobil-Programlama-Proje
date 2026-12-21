package com.example.mobilprogramlamaproje;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private enum Phase {
        FIRST_PLAYER_CREATE,
        PLAYING_MELODY,
        PLAYER_REPEAT,
        PLAYER_APPEND_THREE,
        GAME_OVER
    }

    private static final long NOTE_PLAY_DELAY_MS = 500L; // 2 vuruş/saniye
    private static final long ELIMINATED_FLASH_MS = 700L;
    private static final long TURN_TRANSITION_DELAY_MS = 950L; // ses çakışmasını önlemek için
    private static final long GAME_OVER_DELAY_MS = 1100L;
    private static final int APPEND_COUNT = 3;
    private static final int DEFAULT_BG_COLOR = Color.TRANSPARENT;

    private View rootView;
    private TextView tvStatus;
    private TextView tvChainBadge;
    private LinearProgressIndicator progressTurn;
    private Button btnReplay;
    private Button btnAction;
    private final Button[] noteButtons = new Button[8];

    private SoundManager soundManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Runnable> melodyRunnables = new ArrayList<>();
    private Runnable resetBgRunnable;
    private Runnable transitionRunnable;
    private Runnable gameOverRunnable;

    private int playerCount = 2;
    private int maxRounds = 5;
    private int currentRound = 1;
    private boolean[] eliminated;
    private int[] eliminatedInRound;
    private boolean[] actedInCurrentRound;
    private int currentPlayerIndex = 0;

    private Phase currentPhase = Phase.FIRST_PLAYER_CREATE;
    private Phase phaseAfterPlayback = Phase.PLAYER_REPEAT;

    private final List<Integer> melody = new ArrayList<>();
    private final List<Integer> currentInput = new ArrayList<>();
    private int appendedThisTurn = 0;

    private final ActivityResultLauncher<Intent> summaryLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                String action = data != null ? data.getStringExtra(SummaryActivity.EXTRA_ACTION) : null;
                if (result.getResultCode() == RESULT_OK && SummaryActivity.ACTION_NEW_GAME.equals(action)) {
                    startNewGame();
                } else {
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        rootView = findViewById(R.id.main);
        final int initialLeft = rootView.getPaddingLeft();
        final int initialTop = rootView.getPaddingTop();
        final int initialRight = rootView.getPaddingRight();
        final int initialBottom = rootView.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );
            return insets;
        });

        int requestedPlayers = getIntent().getIntExtra(StartActivity.EXTRA_PLAYER_COUNT, 2);
        int requestedRounds = getIntent().getIntExtra(StartActivity.EXTRA_MAX_ROUNDS, 5);
        playerCount = Math.max(2, Math.min(8, requestedPlayers));
        maxRounds = Math.max(1, Math.min(20, requestedRounds));

        int[] noteResIds = new int[]{
                R.raw.note_c4,
                R.raw.note_d4,
                R.raw.note_e4,
                R.raw.note_f4,
                R.raw.note_g4,
                R.raw.note_a4,
                R.raw.note_b4,
                R.raw.note_c5
        };

        soundManager = new SoundManager(this, noteResIds, VoiceNotes.isEnabled(this));

        bindViews();
        applyRoundChallengeBanner();
        setupListeners();
        startNewGame();
    }

    private void applyRoundChallengeBanner() {
        String roundChallenge = getIntent().getStringExtra(StartActivity.EXTRA_ROUND_CHALLENGE);
        View cardRoundChallenge = findViewById(R.id.cardRoundChallenge);
        TextView tvRoundChallenge = findViewById(R.id.tvRoundChallenge);
        if (roundChallenge != null && !roundChallenge.trim().isEmpty()) {
            tvRoundChallenge.setText("Meydan Okuma: " + roundChallenge.trim());
            cardRoundChallenge.setVisibility(View.VISIBLE);
        } else {
            cardRoundChallenge.setVisibility(View.GONE);
        }
    }

    private void bindViews() {
        tvStatus = findViewById(R.id.tvStatus);
        tvChainBadge = findViewById(R.id.tvChainBadge);
        progressTurn = findViewById(R.id.progressTurn);
        btnReplay = findViewById(R.id.btnReplay);
        btnAction = findViewById(R.id.btnAction);

        noteButtons[0] = findViewById(R.id.btnNote0);
        noteButtons[1] = findViewById(R.id.btnNote1);
        noteButtons[2] = findViewById(R.id.btnNote2);
        noteButtons[3] = findViewById(R.id.btnNote3);
        noteButtons[4] = findViewById(R.id.btnNote4);
        noteButtons[5] = findViewById(R.id.btnNote5);
        noteButtons[6] = findViewById(R.id.btnNote6);
        noteButtons[7] = findViewById(R.id.btnNote7);
    }

    private void setupListeners() {
        for (int i = 0; i < noteButtons.length; i++) {
            final int noteIndex = i;
            noteButtons[i].setOnClickListener(v -> handleNoteTap(noteIndex));
        }

        btnReplay.setOnClickListener(v -> {
            if (!melody.isEmpty() && currentPhase != Phase.PLAYING_MELODY && currentPhase != Phase.GAME_OVER) {
                playMelodySequence(currentPhase);
            }
        });

        btnAction.setOnClickListener(v -> handleActionButton());
    }

    private void cancelMelodyCallbacks() {
        for (Runnable r : melodyRunnables) {
            handler.removeCallbacks(r);
        }
        melodyRunnables.clear();
    }

    private void cancelPendingTransitions() {
        if (transitionRunnable != null) {
            handler.removeCallbacks(transitionRunnable);
            transitionRunnable = null;
        }
        if (gameOverRunnable != null) {
            handler.removeCallbacks(gameOverRunnable);
            gameOverRunnable = null;
        }
    }

    private void resetBackgroundNow() {
        if (resetBgRunnable != null) {
            handler.removeCallbacks(resetBgRunnable);
            resetBgRunnable = null;
        }
        if (rootView != null) {
            rootView.setBackgroundColor(DEFAULT_BG_COLOR);
        }
    }

    private void updateChainBadge() {
        if (tvChainBadge != null) {
            tvChainBadge.setText("Tur " + currentRound + "/" + maxRounds + " • " + melody.size());
        }
    }

    private void updateProgress(int value) {
        if (progressTurn != null) {
            progressTurn.setProgress(Math.max(0, Math.min(100, value)));
        }
    }

    private void startNewGame() {
        cancelMelodyCallbacks();
        cancelPendingTransitions();
        resetBackgroundNow();
        currentRound = 1;
        eliminated = new boolean[playerCount];
        eliminatedInRound = new int[playerCount];
        actedInCurrentRound = new boolean[playerCount];
        currentPlayerIndex = 0;
        melody.clear();
        currentInput.clear();
        appendedThisTurn = 0;
        updateChainBadge();
        updateProgress(0);

        currentPhase = Phase.FIRST_PLAYER_CREATE;
        setNoteButtonsEnabled(true);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(true);
        btnAction.setText("Bitti");
        tvStatus.setText("Tur 1 • Oyuncu 1: Başlangıç melodisini girin ve Bitti'ye basın");
    }

    private void handleNoteTap(int noteIndex) {
        soundManager.playNote(noteIndex);

        if (currentPhase == Phase.FIRST_PLAYER_CREATE) {
            melody.add(noteIndex);
            updateChainBadge();
            updateProgress(100);
            tvStatus.setText("Tur 1 • Oyuncu 1 melodi uzunluğu: " + melody.size() + " (Bitti'ye basabilirsiniz)");
            return;
        }

        if (currentPhase == Phase.PLAYER_REPEAT) {
            int expectedIndex = melody.get(currentInput.size());
            currentInput.add(noteIndex);

            if (noteIndex != expectedIndex) {
                handlePlayerEliminated();
                return;
            }

            if (currentInput.size() == melody.size()) {
                actedInCurrentRound[currentPlayerIndex] = true;
                appendedThisTurn = 0;
                currentPhase = Phase.PLAYER_APPEND_THREE;
                btnAction.setEnabled(false);
                updateProgress(0);
                tvStatus.setText("Doğru! Oyuncu " + (currentPlayerIndex + 1) + ": 3 nota ekleyin (0/3)");
            } else {
                updateProgress((currentInput.size() * 100) / melody.size());
                tvStatus.setText("Tur " + currentRound + " • Oyuncu " + (currentPlayerIndex + 1) + ": (" + currentInput.size() + "/" + melody.size() + ")");
            }
            return;
        }

        if (currentPhase == Phase.PLAYER_APPEND_THREE) {
            melody.add(noteIndex);
            appendedThisTurn++;
            updateChainBadge();
            updateProgress((appendedThisTurn * 100) / APPEND_COUNT);

            if (appendedThisTurn < APPEND_COUNT) {
                tvStatus.setText("Doğru! Oyuncu " + (currentPlayerIndex + 1) + ": 3 nota ekleyin (" + appendedThisTurn + "/3)");
            } else {
                advanceAfterPlayerCompletedTurn();
            }
        }
    }

    private void handleActionButton() {
        if (currentPhase == Phase.FIRST_PLAYER_CREATE) {
            if (melody.isEmpty()) {
                tvStatus.setText("Oyuncu 1: En az 1 nota girip Bitti'ye basın");
                Toast.makeText(this, "En az 1 nota girmelisiniz!", Toast.LENGTH_SHORT).show();
                return;
            }
            actedInCurrentRound[0] = true;
            int nextPlayer = findNextActivePlayer(0);
            if (nextPlayer == -1 || countActivePlayers() <= 1) {
                scheduleFinishGame();
                return;
            }
            currentPlayerIndex = nextPlayer;
            Toast.makeText(this, "Melodi onaylandı! Sıra Oyuncu " + (currentPlayerIndex + 1) + "'de", Toast.LENGTH_SHORT).show();
            prepareRepeatTurn("");
        }
    }

    private void advanceAfterPlayerCompletedTurn() {
        if (countActivePlayers() <= 1) {
            scheduleFinishGame();
            return;
        }

        int nextPlayer = findNextActivePlayer(currentPlayerIndex);
        if (nextPlayer == -1) {
            scheduleFinishGame();
            return;
        }

        boolean roundFinished = nextPlayer <= currentPlayerIndex;
        if (roundFinished) {
            if (currentRound >= maxRounds) {
                scheduleFinishGame();
                return;
            }
            currentRound++;
            actedInCurrentRound = new boolean[playerCount];
            updateChainBadge();
            Toast.makeText(this, "Yeni Tur " + currentRound + " başlıyor!", Toast.LENGTH_SHORT).show();
        }

        currentPlayerIndex = nextPlayer;
        prepareRepeatTurn(roundFinished ? "Yeni Tur " + currentRound + "! " : "");
    }

    private void handlePlayerEliminated() {
        cancelMelodyCallbacks();
        cancelPendingTransitions();

        int eliminatedPlayer = currentPlayerIndex;
        eliminated[eliminatedPlayer] = true;
        eliminatedInRound[eliminatedPlayer] = currentRound;

        currentPhase = Phase.PLAYING_MELODY;
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);

        if (rootView != null) {
            rootView.setBackgroundColor(ContextCompat.getColor(this, R.color.eliminated_flash_bg));
        }
        Toast.makeText(this, "Oyuncu " + (eliminatedPlayer + 1) + " elendi!", Toast.LENGTH_SHORT).show();

        resetBgRunnable = this::resetBackgroundNow;
        handler.postDelayed(resetBgRunnable, ELIMINATED_FLASH_MS);

        if (countActivePlayers() <= 1) {
            scheduleFinishGame();
            return;
        }

        int nextPlayer = findNextActivePlayer(eliminatedPlayer);
        if (nextPlayer == -1) {
            scheduleFinishGame();
            return;
        }

        boolean roundFinished = nextPlayer <= eliminatedPlayer;
        if (roundFinished) {
            if (currentRound >= maxRounds) {
                scheduleFinishGame();
                return;
            }
            currentRound++;
            actedInCurrentRound = new boolean[playerCount];
            updateChainBadge();
        }

        final int targetPlayer = nextPlayer;
        final boolean isNewRound = roundFinished;
        transitionRunnable = () -> {
            transitionRunnable = null;
            resetBackgroundNow();
            if (currentPhase == Phase.GAME_OVER) {
                return;
            }
            currentPlayerIndex = targetPlayer;
            if (isNewRound) {
                Toast.makeText(this, "Yeni Tur " + currentRound + " başlıyor!", Toast.LENGTH_SHORT).show();
            }
            prepareRepeatTurn("Oyuncu " + (eliminatedPlayer + 1) + " elendi. " + (isNewRound ? "Yeni Tur " + currentRound + "! " : ""));
        };
        handler.postDelayed(transitionRunnable, TURN_TRANSITION_DELAY_MS);
    }

    private void prepareRepeatTurn(String prefixMessage) {
        resetBackgroundNow();
        currentInput.clear();
        appendedThisTurn = 0;
        btnAction.setEnabled(false);
        btnAction.setText("Bitti");
        updateProgress(0);
        playMelodySequence(Phase.PLAYER_REPEAT, prefixMessage + "Tur " + currentRound + " • Sıra: Oyuncu " + (currentPlayerIndex + 1));
    }

    private void playMelodySequence(Phase nextPhase) {
        playMelodySequence(nextPhase, "Melodi dinleniyor...");
    }

    private void playMelodySequence(Phase nextPhase, String bannerText) {
        cancelMelodyCallbacks();
        resetBackgroundNow();
        phaseAfterPlayback = nextPhase;
        currentPhase = Phase.PLAYING_MELODY;
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        tvStatus.setText(bannerText);
        updateProgress(0);

        int totalNotes = melody.size();
        for (int i = 0; i < totalNotes; i++) {
            final int noteToPlay = melody.get(i);
            final int step = i + 1;
            Runnable playStep = () -> {
                soundManager.playNote(noteToPlay);
                updateProgress((step * 100) / totalNotes);
                if (noteToPlay >= 0 && noteToPlay < noteButtons.length) {
                    Button btn = noteButtons[noteToPlay];
                    btn.setSelected(true);
                    Runnable unselect = () -> btn.setSelected(false);
                    melodyRunnables.add(unselect);
                    handler.postDelayed(unselect, 320L);
                }
            };
            melodyRunnables.add(playStep);
            handler.postDelayed(playStep, i * NOTE_PLAY_DELAY_MS);
        }

        long totalDuration = totalNotes * NOTE_PLAY_DELAY_MS + 200L;
        Runnable finishPlayback = () -> {
            currentPhase = phaseAfterPlayback;
            setNoteButtonsEnabled(true);
            btnReplay.setEnabled(true);
            if (currentPhase == Phase.PLAYER_APPEND_THREE) {
                updateProgress((appendedThisTurn * 100) / APPEND_COUNT);
                tvStatus.setText("Doğru! Oyuncu " + (currentPlayerIndex + 1) + ": 3 nota ekleyin (" + appendedThisTurn + "/3)");
            } else {
                updateProgress((currentInput.size() * 100) / Math.max(1, melody.size()));
                tvStatus.setText("Tur " + currentRound + " • Sıra: Oyuncu " + (currentPlayerIndex + 1) + " (" + melody.size() + " nota)");
            }
        };
        melodyRunnables.add(finishPlayback);
        handler.postDelayed(finishPlayback, totalDuration);
    }

    private int countActivePlayers() {
        int active = 0;
        for (boolean isEliminated : eliminated) {
            if (!isEliminated) {
                active++;
            }
        }
        return active;
    }

    private int findNextActivePlayer(int fromIndex) {
        for (int offset = 1; offset <= playerCount; offset++) {
            int candidate = (fromIndex + offset) % playerCount;
            if (!eliminated[candidate]) {
                return candidate;
            }
        }
        return -1;
    }

    private String formatPlayerGroup(List<Integer> playerNumbers) {
        List<String> labels = new ArrayList<>();
        for (int playerNum : playerNumbers) {
            labels.add("Oyuncu " + playerNum);
        }
        return TextUtils.join(", ", labels);
    }

    private void scheduleFinishGame() {
        cancelMelodyCallbacks();
        cancelPendingTransitions();
        currentPhase = Phase.GAME_OVER;
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);
        updateProgress(100);

        gameOverRunnable = () -> {
            gameOverRunnable = null;
            resetBackgroundNow();
            finishGameNow();
        };
        handler.postDelayed(gameOverRunnable, GAME_OVER_DELAY_MS);
    }

    private void finishGameNow() {
        ArrayList<Integer> survivors = new ArrayList<>();
        for (int i = 0; i < playerCount; i++) {
            if (!eliminated[i]) {
                survivors.add(i + 1);
            }
        }

        String summary;
        if (survivors.size() > 1) {
            summary = "Maksimum tur doldu! 1.lik paylaşıldı: " + formatPlayerGroup(survivors);
        } else if (survivors.size() == 1) {
            summary = "Kazanan: Oyuncu " + survivors.get(0);
        } else {
            summary = "Oyun bitti!";
        }

        tvStatus.setText(summary);

        Intent summaryIntent = new Intent(this, SummaryActivity.class);
        summaryIntent.putExtra(SummaryActivity.EXTRA_PLAYER_COUNT, playerCount);
        summaryIntent.putIntegerArrayListExtra(SummaryActivity.EXTRA_SURVIVORS, survivors);
        summaryIntent.putExtra(SummaryActivity.EXTRA_ELIMINATED, eliminated);
        summaryIntent.putExtra(SummaryActivity.EXTRA_ELIMINATED_IN_ROUND, eliminatedInRound);
        summaryIntent.putExtra(SummaryActivity.EXTRA_CURRENT_ROUND, currentRound);
        summaryIntent.putExtra(SummaryActivity.EXTRA_MAX_ROUNDS, maxRounds);
        summaryIntent.putExtra(SummaryActivity.EXTRA_MELODY_LENGTH, melody.size());
        summaryIntent.putExtra(SummaryActivity.EXTRA_SUMMARY_TITLE, summary);
        summaryLauncher.launch(summaryIntent);
    }

    private void setNoteButtonsEnabled(boolean enabled) {
        for (Button button : noteButtons) {
            button.setEnabled(enabled);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        soundManager.resume();
    }

    @Override
    protected void onStop() {
        soundManager.pause();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        cancelMelodyCallbacks();
        cancelPendingTransitions();
        if (resetBgRunnable != null) {
            handler.removeCallbacks(resetBgRunnable);
            resetBgRunnable = null;
        }
        if (soundManager != null) {
            soundManager.release();
        }
        super.onDestroy();
    }
}