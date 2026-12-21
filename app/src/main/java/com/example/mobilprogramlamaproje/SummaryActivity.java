package com.example.mobilprogramlamaproje;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class SummaryActivity extends AppCompatActivity {

    public static final String EXTRA_PLAYER_COUNT = "extra_player_count";
    public static final String EXTRA_SURVIVORS = "extra_survivors";
    public static final String EXTRA_ELIMINATED = "extra_eliminated";
    public static final String EXTRA_ELIMINATED_IN_ROUND = "extra_eliminated_in_round";
    public static final String EXTRA_CURRENT_ROUND = "extra_current_round";
    public static final String EXTRA_MAX_ROUNDS = "extra_max_rounds";
    public static final String EXTRA_MELODY_LENGTH = "extra_melody_length";
    public static final String EXTRA_SUMMARY_TITLE = "extra_summary_title";

    public static final String EXTRA_ACTION = "extra_action";
    public static final String ACTION_NEW_GAME = "action_new_game";
    public static final String ACTION_MAIN_MENU = "action_main_menu";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_summary);
        View root = findViewById(R.id.summaryMain);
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

        Intent intent = getIntent();
        int playerCount = intent.getIntExtra(EXTRA_PLAYER_COUNT, 0);
        ArrayList<Integer> survivors = intent.getIntegerArrayListExtra(EXTRA_SURVIVORS);
        if (survivors == null) {
            survivors = new ArrayList<>();
        }
        boolean[] eliminated = intent.getBooleanArrayExtra(EXTRA_ELIMINATED);
        if (eliminated == null) {
            eliminated = new boolean[playerCount];
        }
        int[] eliminatedInRound = intent.getIntArrayExtra(EXTRA_ELIMINATED_IN_ROUND);
        if (eliminatedInRound == null) {
            eliminatedInRound = new int[playerCount];
        }
        int currentRound = intent.getIntExtra(EXTRA_CURRENT_ROUND, 1);
        int maxRounds = intent.getIntExtra(EXTRA_MAX_ROUNDS, 1);
        int melodyLength = intent.getIntExtra(EXTRA_MELODY_LENGTH, 0);
        String summaryTitle = intent.getStringExtra(EXTRA_SUMMARY_TITLE);
        if (summaryTitle == null || summaryTitle.isEmpty()) {
            summaryTitle = "Oyun bitti!";
        }

        TextView tvSummaryRoundBadge = findViewById(R.id.tvSummaryRoundBadge);
        TextView tvSummaryHeadline = findViewById(R.id.tvSummaryHeadline);
        TextView tvSummaryStats = findViewById(R.id.tvSummaryStats);
        TextView tvLeaderboard = findViewById(R.id.tvLeaderboard);
        Button btnMainMenu = findViewById(R.id.btnMainMenu);
        Button btnNewGame = findViewById(R.id.btnNewGame);

        tvSummaryRoundBadge.setText("Tur " + currentRound + "/" + maxRounds);
        tvSummaryHeadline.setText(summaryTitle);
        tvSummaryStats.setText("Tamamlanan Tur: " + currentRound + "/" + maxRounds
                + " • Son Melodi Uzunluğu: " + melodyLength);
        tvLeaderboard.setText(buildLeaderboardText(playerCount, survivors, eliminated, eliminatedInRound));

        btnNewGame.setOnClickListener(v -> finishWithAction(ACTION_NEW_GAME));
        btnMainMenu.setOnClickListener(v -> finishWithAction(ACTION_MAIN_MENU));
    }

    private void finishWithAction(String action) {
        Intent result = new Intent();
        result.putExtra(EXTRA_ACTION, action);
        setResult(RESULT_OK, result);
        finish();
    }

    private String buildLeaderboardText(
            int playerCount,
            List<Integer> survivors,
            boolean[] eliminated,
            int[] eliminatedInRound
    ) {
        StringBuilder sb = new StringBuilder();
        int currentRank = 1;

        if (!survivors.isEmpty()) {
            sb.append("#").append(currentRank).append(": ")
                    .append(formatPlayerGroup(survivors))
                    .append(survivors.size() > 1 ? " (Eşit 1.lik)" : " (Kazanan)")
                    .append("\n");
            currentRank += survivors.size();
        }

        TreeMap<Integer, List<Integer>> eliminatedByRoundDesc = new TreeMap<>(Collections.reverseOrder());
        int limit = Math.min(playerCount, Math.min(eliminated.length, eliminatedInRound.length));
        for (int i = 0; i < limit; i++) {
            if (eliminated[i]) {
                int round = eliminatedInRound[i] > 0 ? eliminatedInRound[i] : 1;
                List<Integer> group = eliminatedByRoundDesc.get(round);
                if (group == null) {
                    group = new ArrayList<>();
                    eliminatedByRoundDesc.put(round, group);
                }
                group.add(i + 1);
            }
        }

        for (Map.Entry<Integer, List<Integer>> entry : eliminatedByRoundDesc.entrySet()) {
            List<Integer> tiedPlayers = entry.getValue();
            String tieLabel = tiedPlayers.size() > 1
                    ? " (Eşit sıra - Tur " + entry.getKey() + ")"
                    : " (Elenen - Tur " + entry.getKey() + ")";
            sb.append("#").append(currentRank).append(": ")
                    .append(formatPlayerGroup(tiedPlayers))
                    .append(tieLabel)
                    .append("\n");
            currentRank += tiedPlayers.size();
        }

        return sb.toString().trim();
    }

    private String formatPlayerGroup(List<Integer> playerNumbers) {
        List<String> labels = new ArrayList<>();
        for (int playerNum : playerNumbers) {
            labels.add("Oyuncu " + playerNum);
        }
        return TextUtils.join(", ", labels);
    }
}
