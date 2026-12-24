package com.fongmi.android.tv.utils;

import android.util.Base64;

import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;
import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class API2018K {

    private static final String BASE_URL = "https://api.2018k.cn/v3";
    private static final String ID = "68D9D8C218894DC68ECDF51C42330869";
    private static final String KEY = BuildConfig.OPEN_ID;

    private static JSONObject cache;
    private static long cacheTime;
    private static boolean autoStarted;

    private static final long CACHE_TTL = 6 * 60 * 60 * 1000L;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final android.os.Handler HANDLER = new android.os.Handler(android.os.Looper.getMainLooper());

    private static final Runnable REFRESH_TASK = new Runnable() {
        @Override
        public void run() {
            try {
                init(null);
            } finally {
                HANDLER.postDelayed(this, CACHE_TTL);
            }
        }
    };

    public static void init(OnDataListener listener) {
        if (cache != null && System.currentTimeMillis() - cacheTime < CACHE_TTL) {
            if (listener != null) listener.onResult(cache);
            return;
        }
        EXECUTOR.execute(() -> {
            JSONObject result = getData();
            if (result != null && result.length() > 0) {
                cache = result;
                cacheTime = System.currentTimeMillis();
                startAutoRefresh();
                RefreshEvent.notice();
            }
            if (listener != null) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> listener.onResult(result));
            }
        });
    }

    private static void startAutoRefresh() {
        if (autoStarted) return;
        autoStarted = true;
        HANDLER.postDelayed(REFRESH_TASK, CACHE_TTL);
    }

    public static void refresh(OnDataListener listener) {
        clearCache();
        init(listener);
    }

    public static JSONObject getData() {
        String url = BASE_URL + "/getCloudVariables?softwareId=" + ID;
        try {
            String result = OkHttp.string(url);
            JSONObject json = new JSONObject(result);

            String data = json.optString("data");
            String plain;
            if (!data.isEmpty()) {
                plain = decryptOpenSslNative(data, KEY);
            } else {
                plain = json.toString();
            }

            JSONObject obj = parseCloudVariables(plain);
            saveNotice(obj);
            return obj;
        } catch (Exception e) {
            e.printStackTrace();
            return new JSONObject();
        }
    }

    private static JSONObject parseCloudVariables(String plain) {
        JSONObject obj = new JSONObject();
        try {
            JSONArray array = new JSONArray(plain);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;

                String key = item.optString("key");
                String value = item.optString("value");
                String status = item.optString("status");

                if ("notice".equals(key)) {
                    boolean enabled = "y".equalsIgnoreCase(status);
                    obj.put("notice", enabled ? value : "");
                    obj.put("noticeStatus", enabled ? "y" : "n");
                } else {
                    obj.put(key, value);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return obj;
    }

    private static void saveNotice(JSONObject json) {
        try {
            Setting.putNotice(json.optString("notice"));
            Setting.putNoticeSwitch("y".equalsIgnoreCase(json.optString("noticeStatus")));
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    public static void clearCache() {
        cache = null;
    }

    public static boolean hasUpdate(String Ver) {
        String versionName = cache != null ? cache.optString("versionName") : "";
        return compareVersion(versionName, Ver) > 0;
    }

    public static String getDownloadLink() {
        if (cache == null) {
            return "";
        }

        String downloadLink = cache.optString("downloadLink");
        String tagName = cache.optString("tagName");

        if (!downloadLink.isEmpty() && !downloadLink.endsWith("/")) {
            downloadLink += "/";
        }

        while (tagName.startsWith("/")) {
            tagName = tagName.substring(1);
        }

        if (!tagName.isEmpty() && !tagName.endsWith("/")) {
            tagName += "/";
        }

        return downloadLink + tagName;
    }


    public static String getApk(String name) {
        return getDownloadLink() + name + ".apk";
    }

    public static String getNotice() {
        return cache != null ? cache.optString("notice") : "";
    }
    public static String getVersionInfo() {
        return cache != null ? cache.optString("versionInfo") : "";
    }
    public static String getVersion() {
        return cache != null ? cache.optString("versionName") : "";
    }

    public static String getTagName() {
        return cache != null ? cache.optString("tagName") : "";
    }

    public static JSONObject getJson() {
        return cache != null ? cache : new JSONObject();
    }

    private static int compareVersion(String v1, String v2) {
        if (v1 == null || v2 == null) return 0;
        String[] arr1 = v1.split("\\.");
        String[] arr2 = v2.split("\\.");
        int length = Math.max(arr1.length, arr2.length);
        for (int i = 0; i < length; i++) {
            int n1 = parsePart(i < arr1.length ? arr1[i] : null);
            int n2 = parsePart(i < arr2.length ? arr2[i] : null);
            if (n1 != n2) return n1 - n2;
        }
        return 0;
    }

    private static int parsePart(String part) {
        if (part == null || part.isEmpty()) return 0;
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static String decryptOpenSslNative(String data, String passphrase) {
        if (data == null || data.isEmpty() || passphrase == null || passphrase.isEmpty()) {
            return data != null ? data : "";
        }
        try {
            byte[] encrypted = Base64.decode(data, Base64.DEFAULT);
            if (encrypted == null || encrypted.length < 16) {
                return data;
            }

            byte[] salt = new byte[8];
            System.arraycopy(encrypted, 8, salt, 0, 8);
            byte[] cipherBytes = new byte[encrypted.length - 16];
            System.arraycopy(encrypted, 16, cipherBytes, 0, cipherBytes.length);

            byte[] key = new byte[32];
            byte[] iv = new byte[16];
            deriveKeyAndIv(passphrase.getBytes(StandardCharsets.UTF_8), salt, key, iv);

            SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
            IvParameterSpec ivSpec = new IvParameterSpec(iv);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);

            byte[] decrypted = cipher.doFinal(cipherBytes);
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            e.printStackTrace();
            return data;
        }
    }

    private static void deriveKeyAndIv(byte[] pass, byte[] salt, byte[] key, byte[] iv) throws Exception {
        java.security.MessageDigest md5 = java.security.MessageDigest.getInstance("MD5");
        byte[] block = new byte[16];
        int offset = 0;

        while (offset < 48) {
            if (offset > 0) md5.update(block, 0, 16);
            md5.update(pass);
            md5.update(salt);
            md5.digest(block, 0, 16);

            int needed = 48 - offset;
            int copy = Math.min(16, needed);

            if (offset < 32) {
                System.arraycopy(block, 0, key, offset, copy);
            } else {
                System.arraycopy(block, 0, iv, offset - 32, copy);
            }
            offset += copy;
        }
    }

    public interface OnDataListener {
        void onResult(JSONObject json);
    }

    public static class Result {
        public String versionName;
        public String tagName;
        public String notice;
        public String softwareId;

        public static Result from(JSONObject json) {
            Result result = new Result();
            if (json == null) return result;

            result.versionName = json.optString("versionName");
            result.tagName = json.optString("tagName");
            result.notice = json.optString("notice");
            result.softwareId = json.optString("softwareId", ID);
            return result;
        }

        public static Result fromArray(String plain) {
            Result result = new Result();
            try {
                JSONArray array = new JSONArray(plain);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item == null) continue;

                    String key = item.optString("key");
                    String value = item.optString("value");
                    String status = item.optString("status");
                    String softwareId = item.optString("softwareId");

                    switch (key) {
                        case "versionName":
                            result.versionName = value;
                            result.softwareId = softwareId;
                            break;
                        case "tagName":
                            result.tagName = value;
                            break;
                        case "notice":
                            result.notice = "y".equalsIgnoreCase(status) ? value : "";
                            break;
                        default:
                            break;
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return result;
        }
    }
}