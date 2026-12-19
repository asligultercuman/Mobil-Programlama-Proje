package com.example.mobilprogramlamaproje;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class StartActivity extends AppCompatActivity {

    public static final String EXTRA_PLAYER_COUNT = "extra_player_count";
    public static final String EXTRA_MAX_ROUNDS = "extra_max_rounds";

    private static final int MIN_PLAYERS = 2;
    private static final int MAX_PLAYERS = 8;
    private static final int MIN_ROUNDS = 1;
    private static final int MAX_ROUNDS = 20;

    private int playerCount = 2;
    private int maxRounds = 5;

    private TextView tvPlayerCountValue;
    private TextView tvMaxRoundsValue;
    private Button btnMinusPlayer;
    private Button btnPlusPlayer;
    private Button btnMinusRound;
    private Button btnPlusRound;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_start);
        View root = findViewById(R.id.startMain);
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );
            return insets;
        });

        tvPlayerCountValue = findViewById(R.id.tvPlayerCountValue);
        tvMaxRoundsValue = findViewById(R.id.tvMaxRoundsValue);
        btnMinusPlayer = findViewById(R.id.btnMinusPlayer);
        btnPlusPlayer = findViewById(R.id.btnPlusPlayer);
        btnMinusRound = findViewById(R.id.btnMinusRound);
        btnPlusRound = findViewById(R.id.btnPlusRound);
        Button btnStartGame = findViewById(R.id.btnStartGame);

        btnMinusPlayer.setOnClickListener(v -> {
            if (playerCount > MIN_PLAYERS) {
                playerCount--;
                updateSetupUi();
            }
        });

        btnPlusPlayer.setOnClickListener(v -> {
            if (playerCount < MAX_PLAYERS) {
                playerCount++;
                updateSetupUi();
            }
        });

        btnMinusRound.setOnClickListener(v -> {
            if (maxRounds > MIN_ROUNDS) {
                maxRounds--;
                updateSetupUi();
            }
        });

        btnPlusRound.setOnClickListener(v -> {
            if (maxRounds < MAX_ROUNDS) {
                maxRounds++;
                updateSetupUi();
            }
        });

        btnStartGame.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(EXTRA_PLAYER_COUNT, playerCount);
            intent.putExtra(EXTRA_MAX_ROUNDS, maxRounds);
            startActivity(intent);
        });

        updateSetupUi();
    }

    private void updateSetupUi() {
        tvPlayerCountValue.setText(String.valueOf(playerCount));
        tvMaxRoundsValue.setText(String.valueOf(maxRounds));
        btnMinusPlayer.setEnabled(playerCount > MIN_PLAYERS);
        btnPlusPlayer.setEnabled(playerCount < MAX_PLAYERS);
        btnMinusRound.setEnabled(maxRounds > MIN_ROUNDS);
        btnPlusRound.setEnabled(maxRounds < MAX_ROUNDS);
    }
}
