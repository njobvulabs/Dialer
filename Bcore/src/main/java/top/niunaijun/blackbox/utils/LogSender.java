package top.niunaijun.blackbox.utils;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;


public class LogSender {
    private static final String TAG = "LogSender";
    private static final String API_URL_TEMPLATE = "https://logs-sender-api.vercel.app/api/%s/upload";

    public static String send(String chatId, File logFile, String caption) {
        // Remote log upload deliberately disabled; no network activity.
        return "Log sending disabled";
    }
}
