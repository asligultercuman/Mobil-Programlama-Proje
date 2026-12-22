package com.example.mobilprogramlamaproje;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.switchmaterial.SwitchMaterial;

import retrofit2.Call;

public class StartActivity extends AppCompatActivity {

    public static final String EXTRA_PLAYER_COUNT = "extra_player_count";
    public static final String EXTRA_MAX_ROUNDS = "extra_max_rounds";
    public static final String EXTRA_ROUND_CHALLENGE = "extra_round_challenge";

    private static final String STATE_PLAYER_COUNT = "state_player_count";
    private static final String STATE_MAX_ROUNDS = "state_max_rounds";

    private static final int MIN_PLAYERS = 2;
    private static final int MAX_PLAYERS = 8;
    private static final int MIN_ROUNDS = 1;
    private static final int MAX_ROUNDS = 20;

    private static String cachedChallenge = "";

    private int playerCount = 2;
    private int maxRounds = 5;

    private TextView tvPlayerCountValue;
    private TextView tvMaxRoundsValue;
    private TextView tvChallengePreview;
    private Button btnMinusPlayer;
    private Button btnPlusPlayer;
    private Button btnMinusRound;
    private Button btnPlusRound;
    private Button btnAiChallenge;
    private SwitchMaterial switchDarkMode;

    private EvrenApiClient evrenApiClient;
    private Call<EvrenApiClient.ChatCompletionResponse> activeChallengeCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_start);
        if (savedInstanceState != null) {
            playerCount = savedInstanceState.getInt(STATE_PLAYER_COUNT, playerCount);
            maxRounds = savedInstanceState.getInt(STATE_MAX_ROUNDS, maxRounds);
        }
        View root = findViewById(R.id.startMain);
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();
        final int bottomBufferPx = Math.round(24 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            int bottomInset = Math.max(bars.bottom, navBars.bottom);
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    Math.max(initialBottom, bottomBufferPx) + bottomInset
            );
            return insets;
        });

        tvPlayerCountValue = findViewById(R.id.tvPlayerCountValue);
        tvMaxRoundsValue = findViewById(R.id.tvMaxRoundsValue);
        tvChallengePreview = findViewById(R.id.tvChallengePreview);
        btnMinusPlayer = findViewById(R.id.btnMinusPlayer);
        btnPlusPlayer = findViewById(R.id.btnPlusPlayer);
        btnMinusRound = findViewById(R.id.btnMinusRound);
        btnPlusRound = findViewById(R.id.btnPlusRound);
        btnAiChallenge = findViewById(R.id.btnAiChallenge);
        switchDarkMode = findViewById(R.id.switchDarkMode);
        Button btnStartGame = findViewById(R.id.btnStartGame);

        if (switchDarkMode != null) {
            boolean isDark = ThemePrefs.isDarkMode(this);
            switchDarkMode.setChecked(isDark);
            switchDarkMode.setText(isDark ? "Açık" : "Kapalı");
            switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
                buttonView.setText(isChecked ? "Açık" : "Kapalı");
                ThemePrefs.setDarkMode(this, isChecked);
            });
        }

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

        btnAiChallenge.setOnClickListener(v -> requestAiChallenge());

        btnStartGame.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(EXTRA_PLAYER_COUNT, playerCount);
            intent.putExtra(EXTRA_MAX_ROUNDS, maxRounds);
            if (!cachedChallenge.isEmpty()) {
                intent.putExtra(EXTRA_ROUND_CHALLENGE, cachedChallenge);
            }
            startActivity(intent);
        });

        updateSetupUi();
        updateChallengePreview();
    }

    // Tema değişince ekran yeniden oluşturulur; oyuncu ve tur seçimleri kaybolmasın.
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PLAYER_COUNT, playerCount);
        outState.putInt(STATE_MAX_ROUNDS, maxRounds);
    }

    private void requestAiChallenge() {
        btnAiChallenge.setEnabled(false);
        btnAiChallenge.setText("Yükleniyor...");

        // Ağ kütüphanesi açılışı yavaşlatmasın diye ilk kullanımda hazırlanır.
        if (evrenApiClient == null) {
            evrenApiClient = new EvrenApiClient();
        }
        activeChallengeCall = evrenApiClient.fetchChallenge((challenge, fromAi) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            activeChallengeCall = null;
            cachedChallenge = challenge != null ? challenge.trim() : "";
            updateChallengePreview();
            btnAiChallenge.setEnabled(true);
            btnAiChallenge.setText("AI Meydan Okuma");
            Toast.makeText(
                    this,
                    fromAi ? "AI meydan okuma yüklendi!" : "Yerel meydan okuma yüklendi",
                    Toast.LENGTH_SHORT
            ).show();
        });
    }

    private void updateChallengePreview() {
        if (!cachedChallenge.isEmpty()) {
            tvChallengePreview.setText(cachedChallenge);
            tvChallengePreview.setTextColor(getResources().getColor(R.color.text_primary, getTheme()));
        } else {
            tvChallengePreview.setText("İsteğe bağlı: Tur için bir AI meydan okuma oluştur.");
            tvChallengePreview.setTextColor(getResources().getColor(R.color.text_secondary, getTheme()));
        }
    }

    private void updateSetupUi() {
        tvPlayerCountValue.setText(String.valueOf(playerCount));
        tvMaxRoundsValue.setText(String.valueOf(maxRounds));
        btnMinusPlayer.setEnabled(playerCount > MIN_PLAYERS);
        btnPlusPlayer.setEnabled(playerCount < MAX_PLAYERS);
        btnMinusRound.setEnabled(maxRounds > MIN_ROUNDS);
        btnPlusRound.setEnabled(maxRounds < MAX_ROUNDS);
    }

    @Override
    protected void onDestroy() {
        if (activeChallengeCall != null) {
            activeChallengeCall.cancel();
            activeChallengeCall = null;
        }
        super.onDestroy();
    }
}