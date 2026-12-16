package com.example.mobilprogramlamaproje;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class MainActivity extends AppCompatActivity {

    private enum Phase {
        SETUP,
        FIRST_PLAYER_CREATE,
        PLAYING_MELODY,
        PLAYER_REPEAT,
        PLAYER_APPEND_THREE,
        GAME_OVER
    }

    private static final long NOTE_PLAY_DELAY_MS = 500L; // 2 vuruş/saniye
    private static final int APPEND_COUNT = 3;
    private static final int DEFAULT_BG_COLOR = Color.parseColor("#F8F4F6");
    private static final int ELIMINATED_BG_COLOR = Color.parseColor("#FADBD8");

    private TextView tvPlayerCount;
    private TextView tvMaxRounds;
    private TextView tvStatus;
    private TextView tvChainBadge;
    private Button btnMinusPlayer;
    private Button btnPlusPlayer;
    private Button btnMinusRound;
    private Button btnPlusRound;
    private Button btnStartGame;
    private Button btnReplay;
    private Button btnAction;
    private final Button[] noteButtons = new Button[8];

    private SoundManager soundManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int playerCount = 2;
    private int maxRounds = 5;
    private int currentRound = 1;
    private boolean[] eliminated;
    private int[] eliminatedInRound;
    private boolean[] actedInCurrentRound;
    private int currentPlayerIndex = 0;

    private Phase currentPhase = Phase.SETUP;
    private Phase phaseAfterPlayback = Phase.PLAYER_REPEAT;

    private final List<Integer> melody = new ArrayList<>();
    private final List<Integer> currentInput = new ArrayList<>();
    private int appendedThisTurn = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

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

        soundManager = new SoundManager(this, noteResIds);

        bindViews();
        setupListeners();
        updateSetupTexts();
        enterSetupPhase("Oyuncu ve maksimum tur seçip Başlat'a basın");
    }

    private void bindViews() {
        tvPlayerCount = findViewById(R.id.tvPlayerCount);
        tvMaxRounds = findViewById(R.id.tvMaxRounds);
        tvStatus = findViewById(R.id.tvStatus);
        tvChainBadge = findViewById(R.id.tvChainBadge);
        btnMinusPlayer = findViewById(R.id.btnMinusPlayer);
        btnPlusPlayer = findViewById(R.id.btnPlusPlayer);
        btnMinusRound = findViewById(R.id.btnMinusRound);
        btnPlusRound = findViewById(R.id.btnPlusRound);
        btnStartGame = findViewById(R.id.btnStartGame);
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
        btnMinusPlayer.setOnClickListener(v -> {
            if (currentPhase == Phase.SETUP && playerCount > 2) {
                playerCount--;
                updateSetupTexts();
            }
        });

        btnPlusPlayer.setOnClickListener(v -> {
            if (currentPhase == Phase.SETUP && playerCount < 8) {
                playerCount++;
                updateSetupTexts();
            }
        });

        btnMinusRound.setOnClickListener(v -> {
            if (currentPhase == Phase.SETUP && maxRounds > 1) {
                maxRounds--;
                updateSetupTexts();
            }
        });

        btnPlusRound.setOnClickListener(v -> {
            if (currentPhase == Phase.SETUP && maxRounds < 20) {
                maxRounds++;
                updateSetupTexts();
            }
        });

        btnStartGame.setOnClickListener(v -> startNewGame());

        for (int i = 0; i < noteButtons.length; i++) {
            final int noteIndex = i;
            noteButtons[i].setOnClickListener(v -> handleNoteTap(noteIndex));
        }

        btnReplay.setOnClickListener(v -> {
            if (!melody.isEmpty() && currentPhase != Phase.PLAYING_MELODY && currentPhase != Phase.SETUP && currentPhase != Phase.GAME_OVER) {
                playMelodySequence(currentPhase);
            }
        });

        btnAction.setOnClickListener(v -> handleActionButton());
    }

    private void updateSetupTexts() {
        tvPlayerCount.setText("Players: " + playerCount);
        tvMaxRounds.setText("Max Rounds: " + maxRounds);
    }

    private void updateChainBadge() {
        if (tvChainBadge != null) {
            tvChainBadge.setText("Tur " + currentRound + "/" + maxRounds + " • " + melody.size());
        }
    }

    private void enterSetupPhase(String statusMessage) {
        handler.removeCallbacksAndMessages(null);
        findViewById(R.id.main).setBackgroundColor(DEFAULT_BG_COLOR);
        currentPhase = Phase.SETUP;
        currentRound = 1;
        melody.clear();
        currentInput.clear();
        appendedThisTurn = 0;
        updateChainBadge();

        setPlayerSetupEnabled(true);
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);
        btnAction.setText("Bitti");
        tvStatus.setText(statusMessage);
    }

    private void startNewGame() {
        handler.removeCallbacksAndMessages(null);
        findViewById(R.id.main).setBackgroundColor(DEFAULT_BG_COLOR);
        currentRound = 1;
        eliminated = new boolean[playerCount];
        eliminatedInRound = new int[playerCount];
        actedInCurrentRound = new boolean[playerCount];
        currentPlayerIndex = 0;
        melody.clear();
        currentInput.clear();
        appendedThisTurn = 0;
        updateChainBadge();

        currentPhase = Phase.FIRST_PLAYER_CREATE;
        setPlayerSetupEnabled(false);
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
                tvStatus.setText("Doğru! Oyuncu " + (currentPlayerIndex + 1) + ": 3 nota ekleyin (0/3)");
            } else {
                tvStatus.setText("Tur " + currentRound + " • Oyuncu " + (currentPlayerIndex + 1) + ": (" + currentInput.size() + "/" + melody.size() + ")");
            }
            return;
        }

        if (currentPhase == Phase.PLAYER_APPEND_THREE) {
            melody.add(noteIndex);
            appendedThisTurn++;
            updateChainBadge();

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
                return;
            }
            actedInCurrentRound[0] = true;
            int nextPlayer = findNextActivePlayer(0);
            if (nextPlayer == -1 || countActivePlayers() <= 1) {
                finishGame();
                return;
            }
            currentPlayerIndex = nextPlayer;
            prepareRepeatTurn("");
        }
    }

    private void advanceAfterPlayerCompletedTurn() {
        if (countActivePlayers() <= 1) {
            finishGame();
            return;
        }

        int nextPlayer = findNextActivePlayer(currentPlayerIndex);
        if (nextPlayer == -1) {
            finishGame();
            return;
        }

        boolean roundFinished = nextPlayer <= currentPlayerIndex;
        if (roundFinished) {
            if (currentRound >= maxRounds) {
                finishGame();
                return;
            }
            currentRound++;
            actedInCurrentRound = new boolean[playerCount];
            updateChainBadge();
        }

        currentPlayerIndex = nextPlayer;
        prepareRepeatTurn(roundFinished ? "Yeni Tur " + currentRound + "! " : "");
    }

    private void handlePlayerEliminated() {
        int eliminatedPlayer = currentPlayerIndex;
        eliminated[eliminatedPlayer] = true;
        eliminatedInRound[eliminatedPlayer] = currentRound;

        findViewById(R.id.main).setBackgroundColor(ELIMINATED_BG_COLOR);
        Toast.makeText(this, "Oyuncu " + (eliminatedPlayer + 1) + " elendi!", Toast.LENGTH_SHORT).show();
        handler.postDelayed(() -> {
            if (currentPhase != Phase.GAME_OVER && currentPhase != Phase.SETUP) {
                findViewById(R.id.main).setBackgroundColor(DEFAULT_BG_COLOR);
            }
        }, 700L);

        if (countActivePlayers() <= 1) {
            finishGame();
            return;
        }

        int nextPlayer = findNextActivePlayer(eliminatedPlayer);
        if (nextPlayer == -1) {
            finishGame();
            return;
        }

        boolean roundFinished = nextPlayer <= eliminatedPlayer;
        if (roundFinished) {
            if (currentRound >= maxRounds) {
                finishGame();
                return;
            }
            currentRound++;
            actedInCurrentRound = new boolean[playerCount];
            updateChainBadge();
        }

        currentPlayerIndex = nextPlayer;
        prepareRepeatTurn("Oyuncu " + (eliminatedPlayer + 1) + " elendi. ");
    }

    private void prepareRepeatTurn(String prefixMessage) {
        currentInput.clear();
        appendedThisTurn = 0;
        btnAction.setEnabled(false);
        btnAction.setText("Bitti");
        playMelodySequence(Phase.PLAYER_REPEAT, prefixMessage + "Tur " + currentRound + " • Sıra: Oyuncu " + (currentPlayerIndex + 1));
    }

    private void playMelodySequence(Phase nextPhase) {
        playMelodySequence(nextPhase, "Melodi dinleniyor...");
    }

    private void playMelodySequence(Phase nextPhase, String bannerText) {
        handler.removeCallbacksAndMessages(null);
        phaseAfterPlayback = nextPhase;
        currentPhase = Phase.PLAYING_MELODY;
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        tvStatus.setText(bannerText);

        for (int i = 0; i < melody.size(); i++) {
            final int noteToPlay = melody.get(i);
            handler.postDelayed(() -> soundManager.playNote(noteToPlay), i * NOTE_PLAY_DELAY_MS);
        }

        long totalDuration = melody.size() * NOTE_PLAY_DELAY_MS + 200L;
        handler.postDelayed(() -> {
            currentPhase = phaseAfterPlayback;
            setNoteButtonsEnabled(true);
            btnReplay.setEnabled(true);
            tvStatus.setText("Tur " + currentRound + " • Sıra: Oyuncu " + (currentPlayerIndex + 1) + " (" + melody.size() + " nota)");
        }, totalDuration);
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

    private String buildLeaderboardText(List<Integer> survivors) {
        StringBuilder sb = new StringBuilder();
        int currentRank = 1;

        if (!survivors.isEmpty()) {
            sb.append("#").append(currentRank).append(": ")
                    .append(formatPlayerGroup(survivors))
                    .append(survivors.size() > 1 ? " (Eşit 1.lik)" : " (Kazanan)")
                    .append("\n");
            currentRank += survivors.size();
        }

        // Aynı turda elenenleri grupla ve en son elenen turdan ilk elenen tura doğru sırala
        TreeMap<Integer, List<Integer>> eliminatedByRoundDesc = new TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < playerCount; i++) {
            if (eliminated[i]) {
                int round = eliminatedInRound[i] > 0 ? eliminatedInRound[i] : 1;
                eliminatedByRoundDesc.computeIfAbsent(round, k -> new ArrayList<>()).add(i + 1);
            }
        }

        for (Map.Entry<Integer, List<Integer>> entry : eliminatedByRoundDesc.entrySet()) {
            List<Integer> tiedPlayers = entry.getValue();
            String tieLabel = tiedPlayers.size() > 1 ? " (Eşit sıra - Tur " + entry.getKey() + ")" : " (Elenen - Tur " + entry.getKey() + ")";
            sb.append("#").append(currentRank).append(": ")
                    .append(formatPlayerGroup(tiedPlayers))
                    .append(tieLabel)
                    .append("\n");
            currentRank += tiedPlayers.size();
        }

        sb.append("\nTamamlanan Tur: ").append(currentRound).append("/").append(maxRounds);
        sb.append("\nSon Melodi Uzunluğu: ").append(melody.size());
        return sb.toString();
    }

    private String formatPlayerGroup(List<Integer> playerNumbers) {
        List<String> labels = new ArrayList<>();
        for (int playerNum : playerNumbers) {
            labels.add("Oyuncu " + playerNum);
        }
        return String.join(", ", labels);
    }

    private void finishGame() {
        handler.removeCallbacksAndMessages(null);
        currentPhase = Phase.GAME_OVER;
        setPlayerSetupEnabled(true);
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);

        List<Integer> survivors = new ArrayList<>();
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

        new AlertDialog.Builder(this)
                .setTitle("Liderlik Tablosu")
                .setMessage(buildLeaderboardText(survivors))
                .setCancelable(false)
                .setPositiveButton("Yeni oyun", (dialog, which) -> startNewGame())
                .setNegativeButton("Ana menü", (dialog, which) -> enterSetupPhase("Oyuncu ve maksimum tur seçip Başlat'a basın"))
                .show();
    }

    private void setPlayerSetupEnabled(boolean enabled) {
        btnMinusPlayer.setEnabled(enabled);
        btnPlusPlayer.setEnabled(enabled);
        btnMinusRound.setEnabled(enabled);
        btnPlusRound.setEnabled(enabled);
        btnStartGame.setEnabled(enabled);
    }

    private void setNoteButtonsEnabled(boolean enabled) {
        for (Button button : noteButtons) {
            button.setEnabled(enabled);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (soundManager != null) {
            soundManager.release();
        }
        super.onDestroy();
    }
}