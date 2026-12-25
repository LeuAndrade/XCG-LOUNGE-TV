package tv.aurora;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

class Net {
  static JSONObject obj(Object... kv) {
    JSONObject o = new JSONObject();
    try {
      for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
    return o;
  }

  static JSONArray arr(JSONObject o, String k) {
    JSONArray a = o.optJSONArray(k);
    return a == null ? new JSONArray() : a;
  }

  static JSONObject sub(JSONObject o, String k) {
    JSONObject a = o.optJSONObject(k);
    return a == null ? obj() : a;
  }

  static String val(JSONObject o, String k) {
    return o.isNull(k) ? "" : o.optString(k, "");
  }

  static String enc(String s) {
    try {
      return URLEncoder.encode(s, "UTF-8");
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  static String form(String... v) {
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < v.length; i += 2) {
      if (i > 0) s.append("&");
      s.append(v[i]).append("=").append(enc(v[i + 1]));
    }
    return s.toString();
  }

  static byte[] bytes(InputStream in, int max) throws IOException {
    try (InputStream src = in;
        ByteArrayOutputStream b = new ByteArrayOutputStream()) {
      byte[] buf = new byte[16384];
      int n;
      while ((n = src.read(buf)) != -1) {
        if (b.size() + n > max) throw new IOException("Limite de dados");
        b.write(buf, 0, n);
      }
      return b.toByteArray();
    }
  }

  static class Failure extends IOException {
    int status;
    String reason;

    Failure(String host, int code, String body) {
      super(host + " • HTTP " + code);
      status = code;
      reason = "";
      try {
        JSONObject j = new JSONObject(body);
        reason = val(j, "error");
        if (!reason.matches("[a-z_]{1,50}")) reason = "";
      } catch (Exception ignored) {
      }
    }
  }

  static String http(String url, String method, Object data, String... headers) throws Exception {
    return fetch(url, method, data, headers, 0);
  }

  static String fetch(String url, String method, Object data, String[] headers, int redirects)
      throws Exception {
    URL u = new URL(url);
    if (!u.getProtocol().equals("https")) throw new IOException("HTTPS");
    HttpURLConnection c = (HttpURLConnection) u.openConnection();
    try {
      c.setInstanceFollowRedirects(false);
      c.setRequestMethod(method);
      c.setConnectTimeout(9000);
      c.setReadTimeout(16000);
      c.setRequestProperty("Accept", "application/json, text/html");
      for (int i = 0; i < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
      if (data != null) {
        c.setDoOutput(true);
        c.setRequestProperty(
            "Content-Type",
            data instanceof String ? "application/x-www-form-urlencoded" : "application/json");
        try (OutputStream out = c.getOutputStream()) {
          out.write(data.toString().getBytes(StandardCharsets.UTF_8));
        }
      }
      int code = c.getResponseCode();
      if (code >= 300
          && code < 400
          && method.equals("GET")
          && headers.length == 0
          && redirects < 4
          && c.getHeaderField("Location") != null) {
        URL next = new URL(u, c.getHeaderField("Location"));
        if (next.getHost().equals(u.getHost())
            && next.getProtocol().equals("https")
            && next.getUserInfo() == null) {
          c.disconnect();
          return fetch(next.toString(), method, null, headers, redirects + 1);
        }
      }
      if (code < 200 || code >= 300) {
        InputStream in = c.getErrorStream();
        throw new Failure(
            u.getHost(), code, in == null ? "" : new String(bytes(in, 262144), "UTF-8"));
      }
      return new String(bytes(c.getInputStream(), 6000000), "UTF-8");
    } finally {
      c.disconnect();
    }
  }

  static JSONObject json(String url, Object body, String... h) throws Exception {
    String s = http(url, body == null ? "GET" : "POST", body, h);
    if (url.endsWith("/ice") && s.trim().startsWith("["))
      return obj("candidates", new JSONArray(s));
    return s.trim().isEmpty() ? obj() : new JSONObject(s);
  }

  static String error(Throwable e) {
    if (e instanceof Failure) return e.getMessage();
    if (e instanceof JSONException) return "Dados incompatíveis";
    if (e instanceof IOException && e.getClass() == IOException.class) return e.getMessage();
    return e.getClass().getSimpleName();
  }
}
