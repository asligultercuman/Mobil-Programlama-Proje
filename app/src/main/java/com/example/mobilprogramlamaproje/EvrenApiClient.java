package com.example.mobilprogramlamaproje;

import androidx.annotation.NonNull;

import com.google.gson.annotations.SerializedName;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.Header;
import retrofit2.http.Headers;
import retrofit2.http.POST;

public class EvrenApiClient {

    public interface ChallengeCallback {
        void onResult(String challenge, boolean fromAi);
    }

    private static final String BASE_URL = "https://evren-llmapi.ssyz.org.tr/v1/";
    private static final String MODEL_NAME = "deepseek-v4.1-flash";
    private static final String USER_PROMPT =
            "Do-Re-Mi-Fa-Sol-La-Si-Do notalarıyla oynanan 3 notalık melodi zinciri hafıza oyunu için "
                    + "tek cümlelik, kısa ve eğlenceli Türkçe bir meydan okuma yaz. Sadece meydan okuma cümlesini döndür.";

    private static final String[] LOCAL_FALLBACK_CHALLENGES = new String[]{
            "Bu turda her eklediğin 3 notada mutlaka Do ve Sol notalarını bir arada kullan!",
            "Aynı notayı art arda iki kez basmadan yükselen bir 3 notalık melodi ekle!",
            "Ekleyeceğin 3 notayı Mi-Fa-Sol veya Sol-La-Si gibi komşu notalardan seçerek zinciri uzat!",
            "Bu turda her oyuncu son notasında mutlaka ince Do (C5) veya kalın Do (C4) kullansın!",
            "Sadece Do, Mi, Sol ve ince Do notalarıyla uyumlu bir 3 notalık akor yürüyüşü ekle!"
    };

    private static int fallbackCursor = 0;

    private final EvrenService service;

    public EvrenApiClient() {
        OkHttpClient httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(httpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        service = retrofit.create(EvrenService.class);
    }

    public Call<ChatCompletionResponse> fetchChallenge(@NonNull ChallengeCallback callback) {
        String apiKey = BuildConfig.EVREN_API_KEY != null ? BuildConfig.EVREN_API_KEY.trim() : "";
        if (apiKey.isEmpty()) {
            callback.onResult(nextFallbackChallenge(), false);
            return null;
        }

        ChatCompletionRequest request = new ChatCompletionRequest(
                MODEL_NAME,
                false,
                120,
                Collections.singletonList(new ChatMessage("user", USER_PROMPT))
        );

        Call<ChatCompletionResponse> call = service.createChatCompletion("Bearer " + apiKey, request);
        call.enqueue(new Callback<ChatCompletionResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChatCompletionResponse> call,
                    @NonNull Response<ChatCompletionResponse> response
            ) {
                if (response.isSuccessful() && response.body() != null) {
                    String content = extractContent(response.body());
                    if (!content.isEmpty()) {
                        callback.onResult(content, true);
                        return;
                    }
                }
                callback.onResult(nextFallbackChallenge(), false);
            }

            @Override
            public void onFailure(@NonNull Call<ChatCompletionResponse> call, @NonNull Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                callback.onResult(nextFallbackChallenge(), false);
            }
        });
        return call;
    }

    private static String extractContent(ChatCompletionResponse body) {
        if (body.choices == null || body.choices.isEmpty()) {
            return "";
        }
        Choice first = body.choices.get(0);
        if (first == null || first.message == null || first.message.content == null) {
            return "";
        }
        String cleaned = first.message.content.replace('\n', ' ').replace('\r', ' ').trim();
        while (cleaned.length() >= 2 && isWrappingQuote(cleaned.charAt(0), cleaned.charAt(cleaned.length() - 1))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
        }
        return cleaned;
    }

    private static boolean isWrappingQuote(char start, char end) {
        return (start == '"' && end == '"')
                || (start == '\'' && end == '\'')
                || (start == '«' && end == '»')
                || (start == '“' && end == '”');
    }

    private static String nextFallbackChallenge() {
        String challenge = LOCAL_FALLBACK_CHALLENGES[fallbackCursor % LOCAL_FALLBACK_CHALLENGES.length];
        fallbackCursor++;
        return challenge;
    }

    private interface EvrenService {
        @Headers("Content-Type: application/json")
        @POST("chat/completions")
        Call<ChatCompletionResponse> createChatCompletion(
                @Header("Authorization") String authorization,
                @Body ChatCompletionRequest request
        );
    }

    private static class ChatCompletionRequest {
        final String model;
        final boolean stream;
        @SerializedName("max_tokens")
        final int maxTokens;
        final List<ChatMessage> messages;

        ChatCompletionRequest(String model, boolean stream, int maxTokens, List<ChatMessage> messages) {
            this.model = model;
            this.stream = stream;
            this.maxTokens = maxTokens;
            this.messages = messages;
        }
    }

    private static class ChatMessage {
        final String role;
        final String content;

        ChatMessage(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    public static class ChatCompletionResponse {
        List<Choice> choices;
    }

    private static class Choice {
        ChatMessage message;
    }
}
