package tv.aurora;

import static tv.aurora.Net.*;
import static tv.aurora.Store.*;

import java.util.*;
import org.json.*;

final class PlayerCard {
  String tag = "", name = "", score = "", image = "", presence = "";
  final ArrayList<Progress> titles = new ArrayList<>();

  static class Progress {
    String title, id, image;
    int earned, total, points, max, percent;
    Game game;

    Progress(JSONObject v, Map<String, Game> catalog) {
      title = val(v, "name");
      id = val(v, "titleId");
      game = catalog.get(id);
      if (title.isEmpty() && game != null) title = game.title;
      image = game == null ? val(v, "displayImage") : game.tile;
      if (image.startsWith("//")) image = "https:" + image;
      JSONObject a = sub(v, "achievement");
      earned = a.optInt("currentAchievements", -1);
      total = a.optInt("totalAchievements", -1);
      points = a.optInt("currentGamerscore", -1);
      max = a.optInt("totalGamerscore", -1);
      percent =
          a.optInt(
              "progressPercentage",
              total > 0 && earned >= 0 ? Math.round(100f * earned / total) : -1);
      percent = Math.min(100, percent);
    }

    String counts() {
      return earned < 0 ? "—" : earned + (total > 0 ? " / " + total : "");
    }

    String score() {
      return points < 0 ? "—" : points + (max > 0 ? " / " + max : "");
    }
  }

  void parse(JSONObject json) throws Exception {
    JSONArray a = json.getJSONArray("profileUsers").getJSONObject(0).getJSONArray("settings");
    for (int i = 0; i < a.length(); i++) {
      JSONObject p = a.getJSONObject(i);
      String s = val(p, "value");
      switch (val(p, "id")) {
        case "Gamertag":
          tag = s;
          break;
        case "GameDisplayName":
          name = s;
          break;
        case "GameDisplayPicRaw":
          image = SocialData.image(s);
          break;
        case "Gamerscore":
          score = s;
          break;
      }
    }
  }

  void history(JSONObject json, Store store) {
    Map<String, Game> map = new HashMap<>();
    for (Game g : store.games.values()) if (!g.xid.isEmpty()) map.put(g.xid, g);
    JSONArray a = arr(json, "titles");
    for (int i = 0; i < a.length(); i++) {
      JSONObject v = a.optJSONObject(i);
      if (v == null || !v.has("achievement")) continue;
      Progress item = new Progress(v, map);
      if (!item.title.isEmpty() && item.id.matches("[0-9]+")) titles.add(item);
    }
  }

  Progress progress(Game g) {
    for (Progress p : titles) if (p.id.equals(g.xid)) return p;
    return null;
  }
}
