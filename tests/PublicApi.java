package tv.aurora;

import java.util.*;
import org.json.*;

public class PublicApi {
  public static void main(String[] args) throws Exception {
    JSONObject data = Store.update(false, new Store(), () -> true);
    Store s = Store.parse(data);
    if (args.length > 0)
      java.nio.file.Files.write(
          java.nio.file.Paths.get(args[0]), data.toString().getBytes("UTF-8"));
    System.out.println(s.games.size() + " • " + s.rows.keySet());
    if (s.games.size() < 100) throw new AssertionError();
    Store.Game g = Store.product("BT5P2X999VH2", s, false, () -> true);
    System.out.println(
        g.title + " / " + g.cloud + " / " + g.shots.size() + " / " + g.channels.keySet());
    if (g.cloud.isEmpty() || g.shots.isEmpty()) throw new AssertionError();
  }
}
