package tv.aurora;

import static tv.aurora.Net.*;

import java.io.*;
import java.util.*;
import org.json.*;

final class Signal {
  static String sdp(Object raw, int depth) throws Exception {
    if (depth > 5 || raw == null) return "";
    if (raw instanceof JSONObject) {
      JSONObject v = (JSONObject) raw;
      if ("failed".equalsIgnoreCase(val(v, "status"))
          || "failure".equalsIgnoreCase(val(v, "status"))
          || "error".equalsIgnoreCase(val(v, "status")))
        throw new IOException("Xbox • SDP recusado");
      for (String k : new String[] {"sdp", "exchangeResponse", "answer"})
        if (!v.isNull(k)) {
          String answer = sdp(v.get(k), depth + 1);
          if (!answer.isEmpty()) return answer;
        }
    } else if (raw instanceof String) {
      String text = ((String) raw).trim();
      if (text.startsWith("v=0")) return text.replace("\r\n", "\n").replace("\n", "\r\n") + "\r\n";
      if (text.startsWith("{") || text.startsWith("\""))
        return sdp(new JSONTokener(text).nextValue(), depth + 1);
    }
    return "";
  }

  static JSONArray ice(Object raw) throws Exception {
    LinkedHashMap<String, JSONObject> result = new LinkedHashMap<>();
    unpack(raw, 0, result);
    return new JSONArray(result.values());
  }

  static void unpack(Object raw, int depth, Map<String, JSONObject> out) throws Exception {
    if (depth > 7 || out.size() > 160 || raw == null) return;
    if (raw instanceof JSONArray) {
      JSONArray a = (JSONArray) raw;
      for (int i = 0; i < a.length(); i++) unpack(a.opt(i), depth + 1, out);
      return;
    }
    if (raw instanceof String) {
      String s = ((String) raw).trim();
      if (s.startsWith("{") || s.startsWith("[") || s.startsWith("\"")) {
        try {
          unpack(new JSONTokener(s).nextValue(), depth + 1, out);
        } catch (JSONException ignored) {
        }
        return;
      }
      raw = obj("candidate", s);
    }
    if (!(raw instanceof JSONObject)) return;
    JSONObject v = (JSONObject) raw;
    for (String k : new String[] {"exchangeResponse", "candidates", "iceCandidates"})
      if (!v.isNull(k)) unpack(v.opt(k), depth + 1, out);
    if (v.opt("candidate") instanceof JSONArray) {
      unpack(v.opt("candidate"), depth + 1, out);
      return;
    }
    String c = val(v, "candidate").trim().replaceFirst("^a=", "");
    if (c.contains("\n") || c.contains("\r") || !c.startsWith("candidate:")) return;
    String[] parts = c.split("\\s+");
    if (parts.length < 8 || !"typ".equalsIgnoreCase(parts[6])) return;
    if ("udp".equalsIgnoreCase(parts[2])) c = c.replaceAll("(?i)\\s+tcptype\\s+\\S+", "");
    if ("tcp".equalsIgnoreCase(parts[2]) && parts[5].equals("9") && c.contains("tcptype active"))
      return;
    int idx = Math.max(0, v.optInt("sdpMLineIndex", 0));
    String mid = val(v, "sdpMid");
    if (mid.isEmpty() || mid.equals("null")) mid = "" + idx;
    JSONObject item = obj("candidate", c, "sdpMLineIndex", idx, "sdpMid", mid);
    if (!val(v, "usernameFragment").isEmpty())
      item.put("usernameFragment", v.getString("usernameFragment"));
    out.put(mid + " " + c, item);
  }

  static JSONObject outbound(JSONArray candidates) throws Exception {
    JSONArray a = ice(candidates), encoded = new JSONArray();
    for (int i = 0; i < a.length(); i++) encoded.put(a.getJSONObject(i).toString());
    if (encoded.length() == 0) throw new IOException("ICE • sem endereço local utilizável");
    return obj("candidates", encoded);
  }
}
