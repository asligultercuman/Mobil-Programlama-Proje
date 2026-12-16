package com.example.mobilprogramlamaproje;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private enum Phase {
        SETUP,
        FIRST_PLAYER_CREATE,
        PLAYING_MELODY,
        PLAYER_REPEAT,
        PLAYER_APPEND_THREE,
        GAME_OVER
    }

    private static final long NOTE_PLAY_DELAY_MS = 550L;
    private static final int APPEND_COUNT = 3;

    private TextView tvPlayerCount;
    private TextView tvStatus;
    private Button btnMinusPlayer;
    private Button btnPlusPlayer;
    private Button btnStartGame;
    private Button btnReplay;
    private Button btnAction;
    private final Button[] noteButtons = new Button[8];

    private SoundManager soundManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int playerCount = 2;
    private boolean[] eliminated;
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
        updatePlayerCountText();
        enterSetupPhase("Select players (2+) and tap Start");
    }

    private void bindViews() {
        tvPlayerCount = findViewById(R.id.tvPlayerCount);
        tvStatus = findViewById(R.id.tvStatus);
        btnMinusPlayer = findViewById(R.id.btnMinusPlayer);
        btnPlusPlayer = findViewById(R.id.btnPlusPlayer);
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
                updatePlayerCountText();
            }
        });

        btnPlusPlayer.setOnClickListener(v -> {
            if (currentPhase == Phase.SETUP && playerCount < 8) {
                playerCount++;
                updatePlayerCountText();
            }
        });

        btnStartGame.setOnClickListener(v -> startNewGame());

        for (int i = 0; i < noteButtons.length; i++) {
            final int noteIndex = i;
            noteButtons[i].setOnClickListener(v -> handleNoteTap(noteIndex));
        }

        btnReplay.setOnClickListener(v -> {
            if (!melody.isEmpty() && currentPhase != Phase.PLAYING_MELODY && currentPhase != Phase.SETUP) {
                playMelodySequence(currentPhase);
            }
        });
        btnAction.setOnClickListener(v -> handleActionButton());
    }

    private void updatePlayerCountText() {
        tvPlayerCount.setText("Players: " + playerCount);
    }


    private void enterSetupPhase(String statusMessage) {
        handler.removeCallbacksAndMessages(null);
        currentPhase = Phase.SETUP;
        melody.clear();
        currentInput.clear();
        appendedThisTurn = 0;

        setPlayerSetupEnabled(true);
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);
        btnAction.setText("Confirm");
        tvStatus.setText(statusMessage);
    }

    private void startNewGame() {
        handler.removeCallbacksAndMessages(null);
        eliminated = new boolean[playerCount];
        currentPlayerIndex = 0;
        melody.clear();
        currentInput.clear();
        appendedThisTurn = 0;

        currentPhase = Phase.FIRST_PLAYER_CREATE;
        setPlayerSetupEnabled(false);
        setNoteButtonsEnabled(true);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(true);
        btnAction.setText("Confirm Melody");
        tvStatus.setText("Player 1: Play a melody of any length, then confirm");
    }

    private void handleNoteTap(int noteIndex) {
        soundManager.playNote(noteIndex);

        if (currentPhase == Phase.FIRST_PLAYER_CREATE) {
            melody.add(noteIndex);
            tvStatus.setText("Player 1 melody length: " + melody.size() + " (tap Confirm when ready)");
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
                if (currentPlayerIndex == 0) {
                    finishGame("Game Over! Player 1 completed the repeat round. Final length: " + melody.size());
                } else {
                    appendedThisTurn = 0;
                    currentPhase = Phase.PLAYER_APPEND_THREE;
                    btnAction.setEnabled(false);
                    tvStatus.setText("Correct! Player " + (currentPlayerIndex + 1) + ": Add 3 notes (0/3)");
                }
            } else {
                tvStatus.setText("Player " + (currentPlayerIndex + 1) + ": Repeating (" + currentInput.size() + "/" + melody.size() + ")");
            }
            return;
        }

        if (currentPhase == Phase.PLAYER_APPEND_THREE) {
            melody.add(noteIndex);
            appendedThisTurn++;

            if (appendedThisTurn < APPEND_COUNT) {
                tvStatus.setText("Correct! Player " + (currentPlayerIndex + 1) + ": Add 3 notes (" + appendedThisTurn + "/3)");
            } else {
                int nextPlayer = findNextActivePlayer(currentPlayerIndex);
                if (nextPlayer == -1) {
                    finishGame("Game Over! All other players eliminated. Final melody length: " + melody.size());
                } else {
                    currentPlayerIndex = nextPlayer;
                    prepareRepeatTurn();
                }
            }
        }
    }

    private void handleActionButton() {
        if (currentPhase == Phase.FIRST_PLAYER_CREATE) {
            if (melody.isEmpty()) {
                tvStatus.setText("Player 1: Tap at least 1 note before confirming");
                return;
            }
            int nextPlayer = findNextActivePlayer(0);
            if (nextPlayer == -1) {
                finishGame("Game Over! No active players left.");
                return;
            }
            currentPlayerIndex = nextPlayer;
            prepareRepeatTurn();
        }
    }

    private void handlePlayerEliminated() {
        int eliminatedPlayer = currentPlayerIndex;
        eliminated[eliminatedPlayer] = true;

        if (eliminatedPlayer == 0) {
            finishGame("Game Over! Player 1 missed the repeat. Final melody length: " + melody.size());
            return;
        }

        int nextPlayer = findNextActivePlayer(eliminatedPlayer);
        if (nextPlayer == -1) {
            finishGame("Game Over! Last active player eliminated. Final melody length: " + melody.size());
            return;
        }

        currentPlayerIndex = nextPlayer;
        prepareRepeatTurn("Player " + (eliminatedPlayer + 1) + " eliminated! ");
    }

    private void prepareRepeatTurn() {
        prepareRepeatTurn("");
    }

    private void prepareRepeatTurn(String prefixMessage) {
        currentInput.clear();
        appendedThisTurn = 0;
        btnAction.setEnabled(false);
        btnAction.setText("Confirm");
        playMelodySequence(Phase.PLAYER_REPEAT, prefixMessage + "Listen to Player " + (currentPlayerIndex + 1) + "'s turn...");
    }

    private void playMelodySequence(Phase nextPhase) {
        playMelodySequence(nextPhase, "Listening...");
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
            tvStatus.setText("Player " + (currentPlayerIndex + 1) + ": Repeat the melody (" + melody.size() + " notes)");
        }, totalDuration);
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

    private void finishGame(String summaryMessage) {
        handler.removeCallbacksAndMessages(null);
        currentPhase = Phase.GAME_OVER;
        setPlayerSetupEnabled(true);
        setNoteButtonsEnabled(false);
        btnReplay.setEnabled(false);
        btnAction.setEnabled(false);
        tvStatus.setText(summaryMessage + " — Tap Start to play again.");
    }

    private void setPlayerSetupEnabled(boolean enabled) {
        btnMinusPlayer.setEnabled(enabled);
        btnPlusPlayer.setEnabled(enabled);
        btnStartGame.setEnabled(true);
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
