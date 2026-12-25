package tv.aurora;

import android.graphics.*;
import android.util.LruCache;
import android.view.View;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

final class Art {
  final View v;
  final LruCache<String, Bitmap> cache;

  Art(View v, int mb) {
    this.v = v;
    cache =
        new LruCache<String, Bitmap>(
            (int) Math.min(mb * 1024 * 1024, Runtime.getRuntime().maxMemory() / 6)) {
          protected int sizeOf(String k, Bitmap b) {
            return b.getAllocationByteCount();
          }
        };
  }

  ThreadPoolExecutor pool = (ThreadPoolExecutor) Executors.newFixedThreadPool(4);
  final Set<String> busy = ConcurrentHashMap.newKeySet();
  final Map<String, Long> fail = new ConcurrentHashMap<>();
  volatile int version;
  volatile boolean pause;

  Art(View v) {
    this(v, 44);
  }

  static String url(String s, int size) {
    if (size <= 160 && !s.startsWith("https://store-images.s-microsoft.com/"))
      return SocialData.image(s);
    return s + (s.contains("?") ? "&" : "?") + "w=" + size + "&q=85&format=jpg";
  }

  Bitmap get(String url, int size) {
    if (pause || url == null || url.isEmpty()) return null;
    String key = url(url, size);
    if (key.isEmpty()) return null;
    Bitmap b = cache.get(key);
    if (b != null) return b;
    if (fail.getOrDefault(key, 0L) > System.currentTimeMillis()
        || pool.getQueue().size() > 24
        || pool.isShutdown()
        || !busy.add(key)) return null;
    int ticket = version;
    pool.execute(
        () -> {
          try {
            if (ticket != version) return;
            URL u = new URL(key);
            if (!u.getProtocol().equals("https")) return;
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(6500);
            c.setReadTimeout(9000);
            byte[] data;
            try {
              data = Net.bytes(c.getInputStream(), 8000000);
            } finally {
              c.disconnect();
            }
            if (ticket != version) return;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = 1;
            while (o.outWidth / o.inSampleSize > size * 1.6 || o.outHeight / o.inSampleSize > 2100)
              o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (bmp == null) throw new IOException();
            if (ticket == version && !pause) {
              cache.put(key, bmp);
              v.postInvalidateOnAnimation();
            }
          } catch (Exception e) {
            fail.put(key, System.currentTimeMillis() + 45000);
          } finally {
            busy.remove(key);
          }
        });
    return null;
  }

  void clear() {
    version++;
    pool.getQueue().clear();
    busy.clear();
    cache.evictAll();
    fail.clear();
  }
}
