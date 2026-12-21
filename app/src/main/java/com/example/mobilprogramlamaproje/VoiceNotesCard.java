package com.example.mobilprogramlamaproje;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.switchmaterial.SwitchMaterial;

/** Başlangıç ekranındaki "Kendi Sesinle Çal" kartı: kaydet, dinle, sil, oyunda kullan. */
final class VoiceNotesCard {

    private static final long PREVIEW_START_DELAY_MS = 300L;
    private static final long PREVIEW_STEP_MS = 350L;

    private final AppCompatActivity activity;
    private final ActivityResultLauncher<String> permissionLauncher;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final TextView tvStatus;
    private final Button btnRecord;
    private final Button btnPreview;
    private final Button btnDelete;
    private final View savedVoiceActions;
    private final SwitchMaterial switchEnabled;

    private VoiceRecorder recorder;
    private SoundManager preview;

    /** onCreate içinde, setContentView'dan sonra oluşturulmalıdır. */
    VoiceNotesCard(AppCompatActivity activity) {
        this.activity = activity;
        tvStatus = activity.findViewById(R.id.tvVoiceStatus);
        btnRecord = activity.findViewById(R.id.btnVoiceRecord);
        btnPreview = activity.findViewById(R.id.btnVoicePreview);
        btnDelete = activity.findViewById(R.id.btnVoiceDelete);
        savedVoiceActions = activity.findViewById(R.id.savedVoiceActions);
        switchEnabled = activity.findViewById(R.id.switchVoiceNotes);

        permissionLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        startRecording();
                    } else {
                        tvStatus.setText("Ses kaydetmek için mikrofon izni gerekiyor. "
                                + "İzni telefonun uygulama ayarlarından da verebilirsin.");
                    }
                });

        btnRecord.setOnClickListener(v -> onRecordClicked());
        btnPreview.setOnClickListener(v -> startPreview());
        btnDelete.setOnClickListener(v -> {
            stopPreview();
            VoiceNotes.delete(activity);
            showIdle();
        });
        showIdle();
    }

    /** Ekran görünmez olunca çağrılır; arka planda mikrofon ve ses açık kalmaz. */
    void onStop() {
        if (recorder != null) {
            recorder.cancel();
            recorder = null;
        }
        stopPreview();
        showIdle();
    }

    private void onRecordClicked() {
        if (recorder != null) {
            recorder.stop();
            btnRecord.setEnabled(false);
        } else if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startRecording();
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void startRecording() {
        stopPreview();
        recorder = new VoiceRecorder(activity, new VoiceRecorder.Listener() {
            @Override
            public void onProcessing() {
                tvStatus.setText("Notalar hazırlanıyor...");
                btnRecord.setEnabled(false);
            }

            @Override
            public void onFinished(VoiceRecorder.Result result) {
                recorder = null;
                if (result == VoiceRecorder.Result.SAVED) {
                    VoiceNotes.setEnabled(activity, true);
                }
                showIdle();
                if (result == VoiceRecorder.Result.SAVED) {
                    startPreview();
                } else if (result == VoiceRecorder.Result.NO_SOUND) {
                    tvStatus.setText("Ses duyulamadı. Mikrofona yaklaşıp tekrar dene.");
                } else {
                    tvStatus.setText("Kayıt yapılamadı. Mikrofonu başka bir uygulama kullanıyor olabilir.");
                }
            }
        });
        tvStatus.setText("Dinliyorum... \"laaa\" de (en fazla 2 saniye)");
        btnRecord.setText("Durdur");
        savedVoiceActions.setVisibility(View.GONE);
        switchEnabled.setVisibility(View.GONE);
        recorder.start();
    }

    private void showIdle() {
        boolean saved = VoiceNotes.exist(activity);
        tvStatus.setText(saved
                ? "8 nota senin sesinden hazır."
                : "Kısa bir ses kaydet, oyundaki 8 nota senin sesinden oluşsun.");
        btnRecord.setText(saved ? "Yeniden Kaydet" : "Ses Kaydet");
        btnRecord.setEnabled(true);
        savedVoiceActions.setVisibility(saved ? View.VISIBLE : View.GONE);
        switchEnabled.setVisibility(saved ? View.VISIBLE : View.GONE);
        switchEnabled.setOnCheckedChangeListener(null);
        switchEnabled.setChecked(VoiceNotes.isEnabled(activity));
        switchEnabled.setOnCheckedChangeListener(
                (button, checked) -> VoiceNotes.setEnabled(activity, checked));
    }

    /** Do'dan Do'ya bütün notaları sırayla çalar. */
    private void startPreview() {
        stopPreview();
        preview = new SoundManager(activity, new int[0], true);
        preview.resume();
        int count = VoiceNoteMaker.NOTE_FREQUENCIES.length;
        for (int i = 0; i < count; i++) {
            int note = i;
            handler.postDelayed(() -> preview.playNote(note), PREVIEW_START_DELAY_MS + i * PREVIEW_STEP_MS);
        }
        handler.postDelayed(this::stopPreview, PREVIEW_START_DELAY_MS + (count + 2) * PREVIEW_STEP_MS);
    }

    private void stopPreview() {
        handler.removeCallbacksAndMessages(null);
        if (preview != null) {
            preview.release();
            preview = null;
        }
    }
}
