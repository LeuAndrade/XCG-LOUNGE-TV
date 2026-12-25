package tv.aurora;

import static tv.aurora.Net.*;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class Regions {
  static final class Site {
    final String id, name, base;
    final boolean primary;

    Site(JSONObject o) throws Exception {
      base = Session.checked(o.getString("baseUri"));
      URL u = new URL(base);
      if (u.getQuery() != null || u.getRef() != null || u.getPort() != -1 && u.getPort() != 443)
        throw new IOException();
      String key = val(o, "name").trim();
      if (key.isEmpty()) key = val(o, "regionName").trim();
      if (key.isEmpty()) key = u.getHost().split("\\.")[0];
      id = key.toLowerCase(Locale.ROOT);
      String label = val(o, "displayName");
      name = label.isEmpty() ? key.replaceAll("([a-z])([A-Z])", "$1 $2").replace('-', ' ') : label;
      primary = o.optBoolean("isDefault");
    }
  }

  final List<Site> all = new ArrayList<>();

  Regions(JSONObject login) throws Exception {
    JSONArray a = login.getJSONObject("offeringSettings").getJSONArray("regions");
    for (int i = 0; i < a.length(); i++)
      try {
        Site s = new Site(a.getJSONObject(i));
        if (!s.id.isEmpty() && find(s.id) == null) all.add(s);
      } catch (Exception ignored) {
      }
    if (all.isEmpty()) throw new IOException("Xbox • região indisponível");
  }

  Site find(String preference) {
    if (preference.isEmpty()) {
      for (Site s : all) if (s.primary) return s;
      return all.isEmpty() ? null : all.get(0);
    }
    for (Site s : all) if (s.id.equals(preference)) return s;
    return null;
  }

  Site resolve(String preference, boolean en) throws IOException {
    Site s = find(preference);
    if (s == null)
      throw new IOException(
          en
              ? "Selected server unavailable. Choose Automatic under Network and servers."
              : "Servidor indisponível. Escolha Automático em Rede e servidores.");
    return s;
  }
}
