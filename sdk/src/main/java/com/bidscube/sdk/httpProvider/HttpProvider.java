package com.bidscube.sdk.httpProvider;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.RestrictTo;

import com.bidscube.sdk.network.BidscubeCallback;
import com.bidscube.sdk.utils.SDKLogger;
import com.bidscube.sdk.network.BidscubeResponse;
import com.bidscube.sdk.network.BidscubeResponseParser;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public class HttpProvider {

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();

    /** Package-visible so unit tests can shorten timeouts. */
    static int connectTimeoutMs = 10_000;
    static int readTimeoutMs = 10_000;

    /**
     * Send HTTP request with raw response callback
     */
    public static void sendGetRequest(String urlString, BidscubeCallback callback) {
        logFormattedUrl("Sending GET request to:", urlString);

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(urlString);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(connectTimeoutMs);
                connection.setReadTimeout(readTimeoutMs);

                int responseCode = connection.getResponseCode();
                SDKLogger.d("HttpProvider", "Response code: " + responseCode);

                if (responseCode == HttpURLConnection.HTTP_NO_CONTENT) {
                    SDKLogger.d("HttpProvider", "HTTP 204 treated as NO_FILL");
                    deliver(() -> callback.onSuccess(responseCode, new BidscubeResponse("", 0)));
                    return;
                }

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    SDKLogger.e("HttpProvider", "HTTP error code: " + responseCode);
                    deliver(() -> callback.onFail(new Exception("HTTP error: " + responseCode)));
                    return;
                }

                java.io.InputStream is = connection.getInputStream();
                java.util.Scanner s = new java.util.Scanner(is).useDelimiter("\\A");
                String responseBody = s.hasNext() ? s.next() : "";
                is.close();
                SDKLogger.d("HttpProvider", "Response body length: " + responseBody.length());

                BidscubeResponse response = BidscubeResponseParser.parse(responseBody);
                if (response != null) {
                    SDKLogger.d("HttpProvider", "Successfully parsed response");
                    deliver(() -> callback.onSuccess(responseCode, response));
                } else {
                    SDKLogger.e("HttpProvider", "Failed to parse response body");
                    deliver(() -> callback.onFail(new Exception("Failed to parse response")));
                }
            } catch (Exception e) {
                SDKLogger.e("HttpProvider", "Request failed: " + e.getMessage(), e);
                deliver(() -> callback.onFail(e));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void deliver(Runnable callback) {
        try {
            Looper main = Looper.getMainLooper();
            if (main != null && Looper.myLooper() != main) {
                new Handler(main).post(callback);
                return;
            }
        } catch (Throwable ignored) {
            // JVM unit tests have no Android main looper.
        }
        callback.run();
    }

    /**
     * Log URL in a formatted, readable way
     */
    private static void logFormattedUrl(String prefix, String urlString) {
        try {
            URL url = new URL(urlString);
            String query = url.getQuery();

            if (query == null || query.isEmpty()) {
                SDKLogger.v("HttpProvider", prefix + " " + urlString);
                return;
            }

            String[] params = query.split("&");

            StringBuilder formattedUrl = new StringBuilder();
            formattedUrl.append(prefix).append("\n");
            formattedUrl.append("Base URL: ").append(url.getProtocol()).append("://").append(url.getHost())
                    .append(url.getPath()).append("\n");
            formattedUrl.append("Parameters:");

            for (String param : params) {
                String[] keyValue = param.split("=", 2);
                if (keyValue.length == 2) {
                    String key = keyValue[0];
                    String value = keyValue[1];

                    try {
                        value = java.net.URLDecoder.decode(value, "UTF-8");
                    } catch (Exception e) {

                    }

                    formattedUrl.append("\n  ").append(key).append(" = ").append(value);
                }
            }

            SDKLogger.v("HttpProvider", formattedUrl.toString());

        } catch (Exception e) {

            SDKLogger.v("HttpProvider", prefix + " " + urlString);
        }
    }
}
