package tv.aurora;

import static android.view.KeyEvent.*;
import static tv.aurora.Board.*;
import static tv.aurora.Net.*;
import static tv.aurora.Store.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity implements Stream.Screen {
  Hub hub;
  Lounge lounge;
  Community community;
  int pendingSocial;
  FrameLayout root, video;
  TextView stats;
  Board b;
  Account account;
  SharedPreferences pref;
  final Handler h = new Handler(Looper.getMainLooper());
  final ExecutorService io = Executors.newFixedThreadPool(3);
  volatile int sync, login, request;
  volatile Stream stream;
  volatile boolean alive, visible;
  boolean en;
  Store store = new Store();
  int loginGroup;
  int from, previousRow, previousCol, returnTo;
  long updated;
  boolean loading, started, failed;
  int[] sizes = {720, 1080, 1440}, rates = {0, 5, 10, 15, 20, 25, 30, 40, 50};

  String chosen;
  int languageId;

  void loadLanguage(String choice) {
    android.os.LocaleList list = getResources().getConfiguration().getLocales();
    Locale[] system = new Locale[list.size()];
    for (int i = 0; i < system.length; i++) system[i] = list.get(i);
    languageId = Languages.resolve(choice, system);
    chosen = Languages.codes[Languages.index(choice)];
    JSONObject words = null;
    if (languageId > 2) {
      String path = "lang/" + Languages.codes[languageId] + ".json";
      try {
        InputStream in;
        try {
          in = getAssets().open(path);
        } catch (IOException failure) {
          in = getClass().getResourceAsStream("/" + path);
          if (in == null) throw failure;
        }
        words = new JSONObject(new String(bytes(in, 500000), "UTF-8"));
      } catch (Exception missing) {
        languageId = 2;
      }
    }
    Languages.current = new Languages(languageId, words);
    en = languageId != 1;
  }

  String languageLabel() {
    return ("auto".equals(chosen) ? t("Automático", "Automatic") + " · " : "")
        + Languages.names[languageId];
  }

  void setLanguage(String choice) {
    loadLanguage(choice);
    pref.edit().putString("uiLanguage", chosen).apply();
    sync++;
    loading = false;
    b.status = "";
    b.note = "";
    hub.regionNote = "";
    buildFeed();
    if (b.page == SET) updateSettings();
    if (stream == null) refresh();
    b.invalidate();
  }

  void selectLanguage() {
    String[] names = Languages.names.clone();
    names[0] = t("Seguir o idioma da TV", "System default");
    new AlertDialog.Builder(this)
        .setTitle(t("Idioma", "Language"))
        .setSingleChoiceItems(
            names,
            Languages.index(chosen),
            (dialog, i) -> {
              dialog.dismiss();
              setLanguage(Languages.codes[i]);
            })
        .setNegativeButton(t("Cancelar", "Cancel"), null)
        .show();
  }

  String t(String pt, String enUS) {
    return Languages.current.text(pt, enUS);
  }

  protected void onCreate(Bundle state) {
    super.onCreate(state);
    alive = visible = true;
    pref = getSharedPreferences("tv", MODE_PRIVATE);
    account = new Account(pref);
    loadLanguage(pref.getString("uiLanguage", "auto"));
    root = new FrameLayout(this);
    video = new FrameLayout(this);
    root.addView(video, -1, -1);
    stats = new TextView(this);
    stats.setTextSize(15);
    stats.setTextColor(Color.WHITE);
    stats.setBackgroundColor(0xce0b1613);
    stats.setPadding(20, 12, 20, 12);
    stats.setVisibility(View.GONE);
    FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
    l.setMargins(24, 24, 24, 24);
    root.addView(stats, l);
    b = new Board(this);
    hub = new Hub(this, b);
    lounge = new Lounge(this);
    root.addView(b, -1, -1);
    setContentView(root);
    b.requestFocus();
    immersive();
    b.status = t("Carregando jogos…", "Loading games…");
    b.genres.add(t("Todos os gêneros", "All genres"));
    if (!account.saved()) showLogin(HOME);
    else b.go(HOME);
    h.postDelayed(carousel, 8000);
    h.postDelayed(autoUpdate, 900000);
    io.execute(
        () -> {
          Store s;
          try {
            try {
              s =
                  parse(
                      new JSONObject(
                          new String(bytes(openFileInput("catalog"), 5000000), "UTF-8")));
            } catch (Exception e) {
              s =
                  parse(
                      new JSONObject(
                          new String(bytes(getAssets().open("seed.json"), 5000000), "UTF-8")));
            }
            Store finalS = s;
            post(
                () -> {
                  store = finalS;
                  buildFeed();
                  refresh();
                });
          } catch (Exception e) {
            post(this::refresh);
          }
        });
  }

  void immersive() {
    getWindow().getDecorView().setSystemUiVisibility(5894);
  }

  public void onWindowFocusChanged(boolean f) {
    super.onWindowFocusChanged(f);
    if (f) immersive();
  }

  protected void onResume() {
    super.onResume();
    visible = true;
    hub.applyAnimation();
    if ((updated > 0 || !store.games.isEmpty()) && System.currentTimeMillis() - updated > 900000)
      refresh();
  }

  protected void onStop() {
    visible = false;
    sync++;
    loading = false;
    checking = "";
    if (lounge.open()) lounge.close();
    if (stream != null) end();
    super.onStop();
  }

  protected void onDestroy() {
    alive = false;
    login++;
    request++;
    sync++;
    if (stream != null) stream.stop();
    h.removeCallbacksAndMessages(null);
    b.mini.pool.shutdownNow();
    b.art.pool.shutdownNow();
    io.shutdownNow();
    super.onDestroy();
  }

  public void onTrimMemory(int level) {
    super.onTrimMemory(level);
    if (b != null && level >= 10) {
      b.art.clear();
      b.mini.clear();
    }
  }

  void post(Runnable r) {
    h.post(
        () -> {
          if (alive) r.run();
        });
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  final Runnable carousel =
      new Runnable() {
        public void run() {
          if (visible
              && stream == null
              && b.page == HOME
              && b.row == 0
              && !lounge.open()
              && b.rail < 0
              && b.animate
              && !b.heroes.isEmpty()) {
            b.hero = (b.hero + 1) % b.heroes.size();
            b.change();
          }
          h.postDelayed(this, 8500);
        }
      };
  final Runnable autoUpdate =
      new Runnable() {
        public void run() {
          if (visible && stream == null) refresh();
          h.postDelayed(this, 900000);
        }
      };

  void refresh() {
    if (stream != null || loading || !alive || !visible) return;
    syncLibrary(false);
    int token = ++sync;
    loading = true;
    b.status = t("Atualizando…", "Updating…");
    b.invalidate();
    boolean lang = en;
    io.execute(
        () -> {
          try {
            JSONObject all =
                Store.update(lang, store, () -> alive && sync == token && stream == null);
            Store next = Store.parse(all);
            if (sync != token) return;
            try (FileOutputStream out = openFileOutput("next", MODE_PRIVATE)) {
              out.write(all.toString().getBytes("UTF-8"));
            }
            getFileStreamPath("next").renameTo(getFileStreamPath("catalog"));
            post(
                () -> {
                  if (token != sync) return;
                  loading = false;
                  updated = System.currentTimeMillis();
                  store = next;
                  b.status = t("Atualizado agora", "Just updated");
                  buildFeed();
                });
          } catch (Exception e) {
            post(
                () -> {
                  if (token != sync) return;
                  loading = false;
                  b.status = t("Cópia local • ", "Local data • ") + Net.error(e);
                  b.invalidate();
                });
          }
        });
  }

  List<Game> saved(String key) {
    List<Game> out = new ArrayList<>();
    for (String id : pref.getString(key, "").split(",")) {
      Game g = store.games.get(id);
      if (g == null) g = library.extra.get(id);
      if (g != null) out.add(g);
    }
    return out;
  }

  boolean has(String key, String id) {
    return Arrays.asList(pref.getString(key, "").split(",")).contains(id);
  }

  void save(String key, String id, boolean add) {
    ArrayList<String> ids = new ArrayList<>(Arrays.asList(pref.getString(key, "").split(",")));
    ids.remove("");
    ids.remove(id);
    if (add) ids.add(0, id);
    if (key.equals("history") && ids.size() > 24) ids.remove(ids.size() - 1);
    pref.edit().putString(key, String.join(",", ids)).apply();
    buildFeed();
  }

  static String norm(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .toLowerCase(Locale.ROOT);
  }

  XboxLibrary library = new XboxLibrary();
  int shelf;
  volatile int libVersion;
  boolean fetching;
  long libTime;

  void syncLibrary(boolean force) {
    if (stream != null || !alive || !visible || fetching || !account.saved()) return;
    if (!force && System.currentTimeMillis() - libTime < 180000) return;
    if (hub.player.tag.isEmpty() || hub.player.image.isEmpty()) hub.loadCard(false);
    int token = ++libVersion, gen = account.generation;
    fetching = true;
    b.invalidate();
    Store snap = store;
    boolean language = en;
    Store.Check check =
        () -> alive && gen == account.generation && token == libVersion && stream == null;
    io.execute(
        () -> {
          XboxLibrary fresh = new XboxLibrary();
          try {
            fresh.cloudData(account, check);
          } catch (Exception e) {
            fresh.historyError = Net.error(e);
          }
          if (check.active())
            try {
              fresh.purchases(account, check);
            } catch (Exception e) {
              fresh.licenseError = Net.error(e);
            }
          if (check.active()) fresh.hydrate(snap, check, language);
          post(
              () -> {
                if (token != libVersion) return;
                fetching = false;
                if (!check.active()) return;
                checking = "";
                library = fresh;
                if (fresh.offered != null && !hub.picking && !hub.loading)
                  hub.regions = fresh.offered;
                libTime = System.currentTimeMillis();
                buildFeed();
                if (b.page == DETAIL && b.detail != null) lookup(b.detail);
              });
        });
  }

  String[] shelfNames() {
    return new String[] {
      t("Jogados recentemente", "Recently played"),
      t("Meus jogos", "Owned games"),
      t("Favoritos", "Favorites")
    };
  }

  List<Game> recent() {
    LinkedHashSet<String> ids = new LinkedHashSet<>(library.recent);
    for (Game g : saved("history")) ids.add(g.id);
    return library.games(ids, store);
  }

  List<Game> shelfGames() {
    return shelf == 0 ? recent() : shelf == 1 ? library.games(library.owned, store) : saved("fav");
  }

  String libraryInfo() {
    if (shelf == 2) return t("Favoritos salvos nesta TV", "Saved on this TV");
    if (!account.saved())
      return t("Entre no Xbox para sincronizar a biblioteca", "Sign in to sync your Xbox library");
    if (fetching) return t("Sincronizando com o Xbox…", "Syncing with Xbox…");
    if (shelf == 0 && !library.recentOK)
      return t(
          "Histórico Xbox indisponível • recentes locais",
          "Xbox history unavailable • local history");
    if (shelf == 1 && !library.licensesOK)
      return t("Licenças não confirmadas • ", "Licenses unconfirmed • ") + library.licenseError;
    return shelf == 0
        ? t("Xbox e esta TV", "Xbox and this TV")
        : t("Licenças diretas ativas da conta", "Active direct licenses");
  }

  String checking = "";

  void lookup(Game game) {
    if (fetching
        || stream != null
        || !account.saved()
        || !visible
        || library.owned.contains(game.id)) return;
    if (library.licensesOK
        && (library.playable.contains(game.id)
            || library.covered.contains(game.id)
            || library.free.contains(game.id))) return;
    int ticket = request, gen = account.generation;
    XboxLibrary target = library;
    String key = game.id;
    checking = key;
    Store.Check active =
        () -> alive && visible && stream == null && gen == account.generation && ticket == request;
    io.execute(
        () -> {
          XboxLibrary result = new XboxLibrary();
          if (active.active())
            try {
              result.cloudData(account, active, key);
            } catch (Exception ignored) {
            }
          if (active.active() && !target.licensesOK)
            try {
              result.purchases(account, active, key);
            } catch (Exception ignored) {
            }
          post(
              () -> {
                if (!active.active() || library != target) return;
                checking = "";
                target.merge(key, result);
                b.invalidate();
              });
        });
  }

  String access(Game g) {
    switch (library.state(g)) {
      case OWNED:
        return t("✓ Você possui este jogo", "✓ Owned");
      case INCLUDED:
        return t("Acesso incluído", "Access included");
      case BUY:
        return g.plans.isEmpty()
            ? t("Compra necessária", "Purchase required")
            : t("Comprar ou assinar", "Buy or subscribe");
      case FREE:
        return t("Gratuito na loja", "Free in store");
      case TRIAL:
        return t("Versão de teste", "Trial access");
      default:
        return !account.saved()
            ? t("Entre para verificar", "Sign in to check")
            : (fetching || checking.equals(g.id))
                ? t("Consultando licença…", "Checking license…")
                : t("Licença não confirmada", "License unconfirmed");
    }
  }

  void buildFeed() {
    b.feed.clear();
    b.heroes.clear();
    List<Game> history = recent();
    if (!history.isEmpty()) b.feed.put(t("Voltar a jogar", "Jump back in"), history);
    for (Map.Entry<String, List<Game>> e : store.rows.entrySet())
      b.feed.put(Languages.feed(e.getKey()), e.getValue());
    Map<String, List<Game>> groups = new TreeMap<>();
    for (Game g : store.games.values()) {
      if (!g.hero.isEmpty() && b.heroes.size() < 6) b.heroes.add(g);
      for (String genre : g.genres) groups.computeIfAbsent(genre, k -> new ArrayList<>()).add(g);
    }
    if (b.heroes.isEmpty() && !store.games.isEmpty())
      b.heroes.add(store.games.values().iterator().next());
    for (Map.Entry<String, List<Game>> e : groups.entrySet())
      if (e.getValue().size() >= 6) b.feed.put(e.getKey(), e.getValue());
    b.genres.clear();
    b.genres.add(t("Todos os gêneros", "All genres"));
    b.genres.addAll(groups.keySet());
    if (b.genre >= b.genres.size()) b.genre = 0;
    if (b.hero >= b.heroes.size()) b.hero = 0;
    if (b.page == HOME && b.row > 0) {
      b.row = Math.min(b.row, b.feed.size());
      b.col = Math.max(0, Math.min(b.col, b.currentRow().size() - 1));
    }
    if (b.page == GRID || b.page == FAV) filter();
    b.invalidate();
  }

  void filter() {
    b.filtered.clear();
    String q = norm(b.search);
    for (Game g : b.page == FAV ? shelfGames() : store.games.values()) {
      if (norm(g.title).contains(q) && (b.genre == 0 || g.genres.contains(b.genres.get(b.genre))))
        b.filtered.add(g);
    }
    if (b.sort != 0)
      b.filtered.sort((a, z) -> (b.sort == 1 ? 1 : -1) * norm(a.title).compareTo(norm(z.title)));
    b.offset = Math.min(b.offset, Math.max(0, (b.filtered.size() - 1) / PAGE * PAGE));
    if (b.row > 0
        && !(b.row == b.gridRows() + 1 && b.hasPages())
        && b.offset + (b.row - 1) * COLS + b.col >= b.filtered.size()) b.row = b.col = 0;
    if (b.row == b.gridRows() + 1 && b.hasPages()) {
      if (!b.hasNext()) b.col = 0;
      else if (b.offset == 0) b.col = 1;
    }
    b.invalidate();
  }

  void browse(int which) {
    community = null;
    b.go(which);
    b.tab = which;
    if (which == FAV) {
      shelf = account.saved() ? 0 : 2;
      syncLibrary(true);
    }
    b.genre = b.offset = b.sort = 0;
    b.search = "";
    filter();
    if (which == GRID && !b.filtered.isEmpty()) b.row = 1;
  }

  void search() {
    input(
        t("Pesquisar jogos", "Search games"),
        b.search,
        90,
        val -> {
          if (val != null) {
            b.search = val.trim();
            b.offset = b.col = b.row = 0;
            filter();
            if (!b.filtered.isEmpty()) b.row = 1;
          }
        });
  }

  void nav(int i) {
    boolean upper = b.rail < 0;
    b.rail = -1;
    if (i == 5 && upper && account.saved()) {
      lounge.popup();
      return;
    }
    if (i < 3) browse(i);
    else if (i == 3) {
      browse(GRID);
      search();
    } else if (i == 4) settings();
    else if (i == 6) {
      pendingSocial = 1;
      if (account.saved()) social(pendingSocial);
      else showLogin(SOCIAL);
    } else if (account.saved()) social(0);
    else showLogin(HOME);
  }

  String[] actions() {
    return new String[] {
      library.state(b.detail) == XboxLibrary.Access.BUY
          ? t("Comprar", "Buy")
          : b.detail.cloud.isEmpty()
              ? t("Ver na loja", "View store")
              : t("▶  Jogar agora", "▶  Play now"),
      has("fav", b.detail.id) ? t("✓ Favorito", "✓ Favorite") : t("+ Favoritos", "+ Favorites"),
      t("Ver na loja", "Open store"),
      t("Sobre", "About")
    };
  }

  void open(Game game) {
    if (b.page != DETAIL) {
      from = b.page;
      previousRow = b.row;
      previousCol = b.col;
    }
    int id = ++request;
    b.go(DETAIL);
    b.sections.clear();
    b.detail = game;
    syncLibrary(false);
    lookup(game);
    b.note = t("Buscando detalhes na loja…", "Fetching details…");
    b.invalidate();
    io.execute(
        () -> {
          try {
            String path = "/products/" + game.id;
            Game g = Store.product(game.id, store, en, () -> id == request && stream == null);
            if (en) {
              try {
                Game english =
                    Store.detail(game.id, http(base(true) + path, "GET", null), store, true);
                g.desc = english.desc;
                g.extras = english.extras;
                g.genres = english.genres;
              } catch (Exception ignored) {
              }
            }
            post(
                () -> {
                  if (id == request && stream == null) {
                    bind(g);
                  }
                });
          } catch (Exception e) {
            post(
                () -> {
                  if (id == request) {
                    b.note =
                        t(
                                "Falha nos detalhes. Pressione Voltar e tente de novo. ",
                                "Details unavailable. Go back to retry. ")
                            + Net.error(e);
                    b.invalidate();
                  }
                });
          }
        });
  }

  void bind(Game g) {
    b.detail = g;
    b.sections.clear();
    if (!g.shots.isEmpty()) {
      List<Game> list = new ArrayList<>();
      for (String s : g.shots) {
        Game x = new Game(g.id);
        x.wide = s;
        x.title = "";
        list.add(x);
      }
      b.sections.put(t("Galeria", "Gallery"), list);
    }
    b.sections.putAll(g.channels);
    b.note = "";
    b.invalidate();
  }

  void detailAction() {
    Game g = b.detail;
    if (b.row > 0) {
      List<Game> row = b.currentRow();
      if (row.isEmpty()) return;
      if (b.row == 1 && !g.shots.isEmpty()) {
        b.photo = b.col;
        b.page = PHOTO;
        b.change();
      } else open(row.get(b.col));
      return;
    }
    switch (b.col) {
      case 0:
        if (g.cloud.isEmpty() || library.state(g) == XboxLibrary.Access.BUY) {
          shop();
          return;
        }
        if (!account.saved()) {
          showLogin(DETAIL);
          return;
        }
        launch();
        break;
      case 1:
        save("fav", g.id, !has("fav", g.id));
        b.invalidate();
        break;
      case 2:
        shop();
        break;
      case 3:
        b.scroll = 0;
        b.page = ABOUT;
        b.change();
        break;
    }
  }

  void shop() {
    b.qr = qr("https://www.xbox.com/pt-br/games/store/-/" + b.detail.id);
    b.page = SHOP;
    b.invalidate();
  }

  static Bitmap qr(String value) {
    try {
      BitMatrix m = new QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 300, 300);
      int[] pixels = new int[90000];
      for (int i = 0; i < 90000; i++)
        pixels[i] = m.get(i % 300, i / 300) ? Color.BLACK : Color.WHITE;
      return Bitmap.createBitmap(pixels, 300, 300, Bitmap.Config.ARGB_8888);
    } catch (Exception e) {
      return null;
    }
  }

  void showLogin(int dest) {
    loginGroup = hub.group;
    returnTo = dest;
    b.qr = null;
    b.go(LOGIN);
  }

  void leaveLogin() {
    login++;
    account.generation++;
    b.qr = null;
    if (returnTo == SOCIAL) {
      b.go(HOME);
      if (account.saved()) social(pendingSocial);
    } else b.go(returnTo);
    if (returnTo == SET) {
      hub.group = loginGroup;
      hub.picking = hub.sidebar = false;
      if (loginGroup == 1) hub.refreshServers();
      updateSettings();
    }
    if (returnTo == FAV) {
      shelf = account.saved() ? 0 : 2;
      filter();
    }
    syncLibrary(true);
    if (returnTo == DETAIL && b.detail != null && b.detail.desc.isEmpty()) open(b.detail);
  }

  void signIn() {
    int token = ++login, gen = ++account.generation;
    b.note = t("Solicitando código à Microsoft…", "Requesting code from Microsoft…");
    b.qr = null;
    b.invalidate();
    io.execute(
        () -> {
          try {
            JSONObject code = account.code();
            String url = code.getString("verification_uri"), v = code.getString("user_code");
            String link = code.optString("verification_uri_complete", url);
            if (link.isEmpty() || link.equals("null")) link = url;
            Bitmap image = qr(link);
            post(
                () -> {
                  if (token != login) return;
                  b.uri = url;
                  b.code = v;
                  b.qr = image;
                  b.note =
                      t("Aguardando confirmação no celular…", "Waiting for phone confirmation…");
                  b.invalidate();
                });
            long expires = SystemClock.elapsedRealtime() + code.optLong("expires_in", 900) * 1000;
            int seconds = Math.max(2, code.optInt("interval", 5));
            while (alive && login == token && SystemClock.elapsedRealtime() < expires) {
              Thread.sleep(seconds * 1000L);
              if (token != login) return;
              JSONObject reply;
              try {
                reply = account.poll(code.getString("device_code"));
              } catch (Failure e) {
                if (e.reason.equals("authorization_pending")) continue;
                if (e.reason.equals("slow_down")) {
                  seconds += 5;
                  continue;
                }
                throw e;
              }
              if (token != login) return;
              account.authorize(reply, gen);
              post(
                  () -> {
                    if (login == token) {
                      leaveLogin();
                      toast(t("Conta Xbox conectada", "Xbox account connected"));
                    }
                  });
              return;
            }
            throw new IOException(t("Código expirado", "Code expired"));
          } catch (Exception e) {
            post(
                () -> {
                  if (token == login) {
                    b.qr = null;
                    b.note =
                        t("Não foi possível entrar. Tente de novo. ", "Sign-in failed. Try again. ")
                            + Net.error(e);
                    b.invalidate();
                  }
                });
          }
        });
  }

  int get(String key, int def) {
    return pref.getInt(key, def);
  }

  void cycle(String k, int def, int max, int by) {
    pref.edit().putInt(k, (get(k, def) + by + max) % max).apply();
  }

  String decoder() {
    return new String[] {t("Compatível", "Compatible"), "FastDecoder", "SurfaceDecoder"}
        [get("mode", 0)];
  }

  void settings() {
    hub.enter();
  }

  void updateSettings() {
    b.panel = t("Configurações", "Settings");
    int rate = rates[get("rate", 0)];
    b.lines =
        new ArrayList<>(
            Arrays.asList(
                t("Motor", "Engine")
                    + "\t"
                    + (get("web", 0) == 1 ? "WebView" : "Native / Hardware"),
                t("Decodificação", "Decoding")
                    + "\t"
                    + (get("web", 0) == 1 ? t("Do WebView", "WebView default") : decoder()),
                t("Resolução", "Resolution") + "\t" + sizes[get("size", 1)] + "p",
                "Bitrate\t" + (rate == 0 ? "Auto" : rate + " Mbps"),
                "FPS\t" + (get("fps", 0) == 0 ? "60" : "30"),
                t("Estatísticas", "Statistics")
                    + "\t"
                    + (get("hud", 0) == 0 ? t("Desativado", "Off") : t("Ativado", "On")),
                t("Teste de rede", "Network test"),
                t("Idioma", "Language") + "\t" + languageLabel(),
                account.saved()
                    ? t("Sair da conta", "Sign out")
                    : t("Entrar com QR", "Sign in with QR")));
    hub.entries();
    b.invalidate();
  }

  String hint() {
    switch (b.choice) {
      case 0:
        return t(
            "Native usa WebRTC e MediaCodec. WebView executa um player local alternativo.",
            "Native uses WebRTC and MediaCodec. WebView runs an alternate local player.");
      case 1:
        return get("web", 0) == 1
            ? t("A decodificação é controlada pelo WebView.", "WebView manages decoding.")
            : new String[] {
                  t(
                      "Decodificador H.264 de hardware padrão do WebRTC.",
                      "Default WebRTC H.264 hardware decoder."),
                  t(
                      "Baixa latência própria. O MediaCodec entrega o vídeo por textura ao"
                          + " renderizador.",
                      "Low latency. MediaCodec outputs textures to the renderer."),
                  t(
                      "Saída direta MediaCodec em SurfaceView. Experimental.",
                      "Direct MediaCodec output to SurfaceView. Experimental.")
                }
                [get("mode", 0)];
      case 2:
      case 3:
      case 4:
        return t(
            "A qualidade efetiva depende da TV, do jogo, da conta e da negociação com o Xbox.",
            "Actual quality depends on your TV, game, account and the Xbox session.");
      case 6:
        return t(
            "Mede o download de uma imagem da Microsoft e o tempo de resposta HTTP. Não mede a"
                + " latência da partida.",
            "Measures a Microsoft image download and HTTP response time. Game latency may differ.");
      default:
        return t(
            "Use ← → para alterar. Voltar retorna ao início. XCG-Lounge TV é um cliente"
                + " independente.",
            "Use ← → to change. Back returns home. XCG-Lounge TV is an independent client.");
    }
  }

  void setting(int by, boolean ok) {
    b.note = "";
    switch (b.choice) {
      case 0:
        cycle("web", 0, 2, by);
        break;
      case 1:
        if (get("web", 0) == 0) cycle("mode", 0, 3, by);
        break;
      case 2:
        cycle("size", 1, 3, by);
        break;
      case 3:
        cycle("rate", 0, rates.length, by);
        break;
      case 4:
        cycle("fps", 0, 2, by);
        break;
      case 5:
        cycle("hud", 0, 2, by);
        break;
      case 6:
        if (ok) network();
        break;
      case 7:
        selectLanguage();
        break;
      case 8:
        if (ok) {
          if (account.saved())
            confirm(
                t("Sair da conta nesta TV?", "Sign out on this TV?"),
                () -> {
                  lounge.reset();
                  account.clear();
                  hub.reset();
                  checking = "";
                  libVersion++;
                  library = new XboxLibrary();
                  libTime = 0;
                  fetching = false;
                  buildFeed();
                  showLogin(HOME);
                });
          else showLogin(HOME);
        }
        break;
    }
    updateSettings();
  }

  void network() {
    if (b.heroes.isEmpty()) return;
    b.note = t("Medindo…", "Measuring…");
    int check = sync;
    Game g = b.heroes.get(0);
    io.execute(
        () -> {
          try {
            long[] times = new long[3];
            long n = 0, ns = 0;
            for (int i = 0; i < 3; i++) {
              if (stream != null || check != sync) return;
              java.net.HttpURLConnection c =
                  (java.net.HttpURLConnection)
                      new java.net.URL(Art.url(g.hero.isEmpty() ? g.tile : g.hero, 1920))
                          .openConnection();
              c.setConnectTimeout(6500);
              c.setReadTimeout(10000);
              c.setUseCaches(false);
              long a = System.nanoTime();
              try (InputStream in = c.getInputStream()) {
                long t = System.nanoTime();
                times[i] = (t - a) / 1000000;
                n += bytes(in, 8000000).length;
                ns += System.nanoTime() - t;
              } finally {
                c.disconnect();
              }
            }
            Arrays.sort(times);
            String msg =
                String.format(
                    Locale.US,
                    "HTTP  %d ms\nDownload  %.1f Mbps\n%.1f MB",
                    times[1],
                    8000. * n / Math.max(1, ns),
                    n / 1000000.);
            post(
                () -> {
                  if (b.page == SET && hub.group == 1 && b.choice == 2) {
                    b.note = msg;
                    b.invalidate();
                  }
                });
          } catch (Exception e) {
            post(
                () -> {
                  if (b.page == SET && hub.group == 1 && b.choice == 2) {
                    b.note = Net.error(e);
                    b.invalidate();
                  }
                });
          }
        });
  }

  interface Result {
    void done(String result);
  }

  void input(String title, String val, int limit, Result result) {
    EditText edit = new EditText(this);
    edit.setSingleLine(true);
    edit.setText(val);
    edit.setSelection(val.length());
    if (limit > 0) edit.setFilters(new InputFilter[] {new InputFilter.LengthFilter(limit)});
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setView(edit)
            .setPositiveButton("OK", (x, k) -> result.done(edit.getText().toString()))
            .setNegativeButton(t("Cancelar", "Cancel"), (x, k) -> result.done(null))
            .setOnCancelListener(x -> result.done(null))
            .create();
    d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    d.show();
    edit.requestFocus();
  }

  void confirm(String question, Runnable ok) {
    new AlertDialog.Builder(this)
        .setTitle(question)
        .setPositiveButton(t("Sim", "Yes"), (x, k) -> ok.run())
        .setNegativeButton(t("Cancelar", "Cancel"), null)
        .show();
  }

  static String clock(long seconds) {
    return seconds < 0 ? "—" : String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
  }

  void launch() {
    launch(false);
  }

  void launch(boolean safe) {
    if (stream != null) return;
    checking = "";
    libVersion++;
    fetching = false;
    sync++;
    request++;
    loading = false;
    started = failed = false;
    b.art.clear();
    b.start = SystemClock.elapsedRealtime();
    b.stage = t("Iniciando o Cloud Gaming…", "Starting Cloud Gaming…");
    b.position = b.estimate = "—";
    b.go(QUEUE);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    mouseSeen = false;
    stream =
        new Stream(
            this,
            this,
            account,
            b.detail.cloud,
            safe ? 720 : sizes[get("size", 1)],
            safe ? 0 : rates[get("rate", 0)],
            safe || get("fps", 0) == 0 ? 60 : 30,
            en,
            !safe && get("web", 0) == 1,
            safe ? 0 : get("mode", 0));
    stream.statsOn = get("hud", 0) == 1;
    try {
      stream.begin(video);
    } catch (Exception | LinkageError e) {
      problem(Net.error(e));
    }
  }

  public void progress(String phase, int position, int estimate) {
    if (phase.startsWith("@")) {
      b.stage = Languages.local(phase.substring(1));
      b.invalidate();
      return;
    }
    b.position = position < 0 ? "—" : "" + position;
    b.estimate = clock(estimate);
    b.stage =
        phase.equals("WaitingForResources")
            ? t("Aguardando na fila", "Waiting in queue")
            : phase.equals("Provisioned")
                ? t("Conectando o vídeo…", "Connecting video…")
                : t("Preparando sua sessão…", "Preparing session…");
    b.invalidate();
  }

  public void playing() {
    if (stream == null || failed) return;
    started = true;
    b.art.pause = true;
    b.art.clear();
    if (b.page == QUEUE) b.go(PLAY);
    library.recent.remove(b.detail.id);
    List<String> prior = new ArrayList<>(library.recent);
    library.recent.clear();
    library.recent.add(b.detail.id);
    library.recent.addAll(prior);
    save("history", b.detail.id, true);
    if (b.page == GUIDE) {
      int old = b.choice;
      guide();
      b.choice = old;
    }
  }

  public void stats(String s) {
    if (stream != null && stream.statsOn && started) {
      stats.setText(
          (stream.web ? "WebView" : stream.mode == 0 ? "Compatível" : decoder()) + "    " + s);
      stats.setVisibility(View.VISIBLE);
    }
  }

  public void problem(String err) {
    if (failed || stream == null) return;
    failed = true;
    Stream owner = stream;
    String diagnostic = owner.negotiating ? "\n" + owner.report() : "";
    String advice =
        owner.negotiating
            ? t(
                "Tente o modo compatível com bitrate automático. A escolha vale só para esta"
                    + " partida.",
                "Try compatible mode with automatic bitrate for this session only.")
            : t(
                "Confira a conta e o plano. Sessões com anúncios podem exigir o cliente oficial.",
                "Check your account and plan. Ad-supported sessions may require the official"
                    + " client.");
    owner.stop();
    new AlertDialog.Builder(this)
        .setTitle(t("Falha na transmissão", "Streaming failed"))
        .setMessage(err + diagnostic + "\n\n" + advice)
        .setCancelable(false)
        .setNeutralButton(
            t("Tentar em 720p", "Retry at 720p"),
            (dialog, i) -> {
              if (stream == owner) {
                end(true);
                launch(true);
              }
            })
        .setPositiveButton(
            t("Voltar aos detalhes", "Back to details"),
            (dialog, i) -> {
              if (stream == owner) end();
            })
        .show();
  }

  void end() {
    end(false);
  }

  void end(boolean retry) {
    if (stream == null) return;
    Stream s = stream;
    stream = null;
    s.stop();
    started = false;
    stats.setVisibility(View.GONE);
    video.removeAllViews();
    b.art.pause = false;
    if (retry) return;
    b.go(DETAIL);
    syncLibrary(true);
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (visible && System.currentTimeMillis() - updated > 900000) refresh();
  }

  void guide() {
    if (stream == null) return;
    stream.wire.reset();
    if (stream.session.offered != null) hub.regions = stream.session.offered;
    community = null;
    b.go(GUIDE);
    hub.tabs = false;
    hub.guideTab = 0;
    b.lines =
        new ArrayList<>(
            Arrays.asList(
                t("Continuar", "Resume"),
                t("Abrir teclado", "Open keyboard"),
                t("Estatísticas", "Statistics")
                    + "\t"
                    + (stream.statsOn ? t("Ativado", "On") : t("Desativado", "Off")),
                t("Botão Xbox", "Xbox button"),
                t("Amigos", "Friends"),
                t("Meu perfil", "My profile"),
                t("Bate-papo", "Chat"),
                t("Conquistas", "Achievements"),
                t("Jogados recentemente", "Recently played"),
                t("Configurações", "Settings"),
                started ? t("Sair do jogo", "Quit game") : t("Cancelar espera", "Cancel queue")));
  }

  void resumePlay() {
    request++;
    community = null;
    b.go(started ? PLAY : QUEUE);
  }

  public void keyboard(String title, String initial, int max) {
    Stream s = stream;
    if (s == null) return;
    s.wire.reset();
    input(
        title.isEmpty() ? t("Teclado do jogo", "Game keyboard") : title,
        initial,
        max > 0 ? max : 256,
        v -> {
          if (stream == s) s.wire.type(v);
        });
  }

  void guideAction() {
    Stream s = stream;
    if (s == null) return;
    switch (b.choice) {
      case 0:
        resumePlay();
        break;
      case 1:
        resumePlay();
        keyboard(t("Digitar • jogos compatíveis", "Type • supported games"), "", 180);
        break;
      case 2:
        s.statsOn = !s.statsOn;
        pref.edit().putInt("hud", s.statsOn ? 1 : 0).apply();
        stats.setVisibility(View.GONE);
        guide();
        b.choice = 2;
        break;
      case 3:
        resumePlay();
        s.wire.buttons = 2;
        s.wire.changed = true;
        s.wire.tick();
        h.postDelayed(
            () -> {
              if (stream == s) s.wire.reset();
            },
            180);
        break;
      case 4:
        social(1);
        break;
      case 5:
        social(0);
        break;
      case 6:
        social(3);
        break;
      case 7:
        social(2);
        break;
      case 8:
        b.go(SOCIAL);
        socialMode = 5;
        hub.guideTab = 0;
        hub.tabs = false;

        b.panel = t("Recentes", "Recent games");
        b.lines = new ArrayList<>();
        b.lines.add(t("Voltar", "Back"));
        for (Game g : recent()) b.lines.add(g.title);
        break;
      case 9:
        settings();
        break;
      case 10:
        confirm(t("Encerrar a sessão?", "End session?"), this::end);
        break;
    }
  }

  static final String CHAT = "xblmessaging.xboxlive.com/network/xbox/users/me/";
  String peer = "", peerName = "";

  String readMessage(JSONObject msg) {
    if (msg.optBoolean("isDeleted")) return t("Mensagem removida", "Message removed");
    JSONArray parts = arr(sub(sub(msg, "contentPayload"), "content"), "parts");
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < parts.length(); i++) {
      JSONObject v = parts.optJSONObject(i);
      if (v != null && val(v, "contentType").equalsIgnoreCase("text")) sb.append(val(v, "text"));
    }
    return sb.length() == 0 ? t("Anexo ou evento", "Attachment or event") : sb.toString();
  }

  void chatAction() {
    final String id = peer, name = peerName;
    if (!id.matches("[0-9]+")) return;
    input(
        t("Mensagem para ", "Message to ") + name,
        "",
        256,
        msg -> {
          if (msg == null || msg.trim().isEmpty()) return;
          confirm(
              t("Enviar para ", "Send to ") + name + "?\n\n" + msg,
              () -> {
                if (!socialActive() || community.mode != 4 || community.sending) return;
                Community activeChat = community;
                activeChat.sending = true;
                io.execute(
                    () -> {
                      try {
                        activeChat.service.check();
                        account.renew();
                        activeChat.service.check();
                        Net.http(
                            "https://" + CHAT + "conversations/users/xuid(" + id + ")",
                            "POST",
                            obj(
                                "parts",
                                new JSONArray()
                                    .put(obj("contentType", "text", "version", 0, "text", msg))),
                            "Authorization",
                            account.web,
                            "x-xbl-contract-version",
                            "1");
                        post(
                            () -> {
                              activeChat.sending = false;
                              if (activeChat.active()) activeChat.load();
                            });
                      } catch (Exception e) {
                        post(
                            () -> {
                              activeChat.sending = false;
                              if (activeChat.active())
                                toast(t("Falha no envio. ", "Send failed. ") + Net.error(e));
                            });
                      }
                    });
              });
        });
  }

  void socialSelect() {
    int i = b.choice;
    if (i == 0) {
      if (socialMode == 4) social(3);
      else back();
      return;
    }
    if (socialMode == 0 && i == 1) {
      social(1);
      return;
    }
    if (socialMode == 0 && i == 2) {
      social(3);
      return;
    }
    if (socialMode == 0) {
      if (i == 3) social(2);
      else if (i == 4) settings();
      else if (i == 5) confirm(t("Encerrar a sessão?", "End session?"), this::end);
      return;
    }
    new AlertDialog.Builder(this).setMessage(b.lines.get(i)).setPositiveButton("OK", null).show();
  }

  int socialMode;

  boolean socialActive() {
    return community != null && community.active();
  }

  void social(int mode) {
    if (mode != 0) {
      new Community(this, mode).enter();
      return;
    }
    community = null;
    request++;
    socialMode = 0;
    hub.tabs = false;
    hub.guideTab = 3;
    b.go(SOCIAL);
    b.panel = t("Meu perfil", "Profile");
    b.lines = new ArrayList<>();
    b.lines.add(t("Voltar", "Back"));
    hub.profile();
  }

  public boolean dispatchTouchEvent(MotionEvent e) {
    if (stream != null && b.page == PLAY && e.isFromSource(InputDevice.SOURCE_MOUSE)) {
      Wire w = stream.wire;
      w.mouse = e.getActionMasked() == MotionEvent.ACTION_UP ? 0 : e.getButtonState();
      w.moved = true;
      w.tick();
      return true;
    }
    return super.dispatchTouchEvent(e);
  }

  void back() {
    if (lounge.open()) {
      lounge.back();
      return;
    }
    if (b.rail >= 0) {
      b.rail = -1;
      b.invalidate();
      return;
    }
    switch (b.page) {
      case LOGIN:
        leaveLogin();
        break;
      case HOME:
        if (b.row > 0) {
          b.row = b.col = 0;
          b.change();
        } else confirm(t("Fechar o XCG-Lounge TV?", "Close XCG-Lounge TV?"), this::finish);
        break;
      case DETAIL:
        request++;
        b.go(from);
        b.row = previousRow;
        b.col = previousCol;
        if (from == SOCIAL) {
          social(0);
          return;
        }
        if (from != HOME) filter();
        else buildFeed();
        break;
      case PHOTO:
      case SHOP:
      case ABOUT:
        b.page = DETAIL;
        b.qr = null;
        b.change();
        break;
      case SET:
        if (hub.picking) {
          hub.picking = false;
          b.invalidate();
          return;
        }
        if (stream != null) guide();
        else if (hub.fromProfile) social(0);
        else browse(HOME);
        return;
      case SOCIAL:
        if (socialActive()) {
          community.back();
          return;
        }
        request++;
        if (socialMode == 4) social(3);
        else if (stream != null) guide();
        else if (socialMode != 0) social(0);
        else browse(HOME);
        break;
      case PLAY:
      case QUEUE:
        guide();
        break;
      case GUIDE:
        resumePlay();
        break;
      default:
        browse(HOME);
    }
  }

  public void onBackPressed() {
    back();
  }

  void changePage(int delta) {
    int n = b.offset + delta * PAGE;
    if (n < 0 || n >= b.filtered.size()) return;
    b.offset = n;
    if (b.row > 0) {
      b.row = 1;
      b.col = 0;
    }
    b.change();
  }

  void gridKey(int dx, int dy, boolean ok) {
    if (b.page == FAV && b.row == 0 && b.col == 0 && ok) {
      String[] names = shelfNames();
      new AlertDialog.Builder(this)
          .setTitle(t("Biblioteca", "Library"))
          .setItems(
              new String[] {
                names[0],
                names[1],
                names[2],
                t("Buscar", "Search"),
                account.saved() ? t("Sincronizar", "Sync") : t("Entrar", "Sign in")
              },
              (d, i) -> {
                if (i < 3) {
                  shelf = i;
                  b.search = "";
                  b.genre = b.offset = 0;
                  filter();
                  syncLibrary(false);
                } else if (i == 3) search();
                else if (account.saved()) syncLibrary(true);
                else showLogin(FAV);
              })
          .show();
      return;
    }
    int rows = b.gridRows(), footer = rows + 1;
    if (dy < 0) {
      b.row--;
      if (b.row < 0) b.tab = b.page;
      else if (b.row == 0) b.col = Math.min(2, b.col);
      else b.col = Math.min(b.col, b.gridCols(b.row) - 1);
    } else if (dy > 0) {
      if (b.row < rows) {
        b.row++;
        b.col = Math.min(b.col, b.gridCols(b.row) - 1);
      } else if (b.row == rows && b.hasPages()) {
        b.row = footer;
        b.col = b.hasNext() ? 1 : 0;
      }
    }
    if (dx != 0) {
      if (dx < 0 && b.col == 0) b.rail = b.page == GRID ? HOME : b.page;
      else if (b.row == footer) {
        if (dx < 0 && b.offset > 0) b.col = 0;
        if (dx > 0 && b.hasNext()) b.col = 1;
      } else b.col = Math.max(0, Math.min(b.col + dx, b.row == 0 ? 2 : b.gridCols(b.row) - 1));
    }
    if (!ok) return;
    if (b.row == footer) {
      changePage(b.col == 0 ? -1 : 1);
      return;
    }
    if (b.row > 0) {
      int i = b.offset + (b.row - 1) * COLS + b.col;
      if (i < b.filtered.size()) open(b.filtered.get(i));
      return;
    }
    switch (b.col) {
      case 0:
        search();
        break;
      case 1:
        new AlertDialog.Builder(this)
            .setTitle(t("Gênero", "Genre"))
            .setItems(
                b.genres.toArray(new String[0]),
                (d, i) -> {
                  b.genre = i;
                  b.offset = 0;
                  filter();
                })
            .show();
        break;
      case 2:
        b.sort = (b.sort + 1) % 3;
        b.offset = 0;
        filter();
        break;
    }
  }

  void key(int dx, int dy, boolean ok) {
    if (lounge.open()) {
      lounge.key(dx, dy, ok);
      b.invalidate();
      return;
    }
    if (b.rail >= 0) {
      for (int i = 0; i < RAIL.length; i++)
        if (RAIL[i] == b.rail) {
          b.rail = RAIL[Math.max(0, Math.min(RAIL.length - 1, i + dy))];
          break;
        }
      if (dx > 0) b.rail = -1;
      else if (ok) nav(b.rail);
      b.invalidate();
      return;
    }
    if (b.row == -1) {
      b.tab = Math.max(0, Math.min(5, b.tab + dx));
      if (b.tab == 4) b.tab = dx < 0 ? 3 : 5;
      if (dy > 0) {
        b.row = b.col = 0;
      }
      if (ok) nav(b.tab);
      b.invalidate();
      return;
    }
    switch (b.page) {
      case HOME:
      case DETAIL:
        boolean home = b.page == HOME;
        if (dy != 0) {
          b.row = Math.min(b.row + dy, home ? b.feed.size() : b.sections.size());
          b.col = 0;
          if (b.row < 0) b.tab = 0;
        }
        if (dx != 0) {
          if (b.row == 0 && home) {
            if (dx < 0 && b.hero == 0) b.rail = 0;
            else if (!b.heroes.isEmpty())
              b.hero = (b.hero + dx + b.heroes.size()) % b.heroes.size();
          } else if (b.col == 0 && dx < 0 && home) b.rail = 0;
          else
            b.col = Math.max(0, Math.min(b.col + dx, b.row == 0 ? 3 : b.currentRow().size() - 1));
        }
        if (ok) {
          if (home) {
            if (b.row == 0 && !b.heroes.isEmpty()) open(b.heroes.get(b.hero));
            else if (b.row > 0 && !b.currentRow().isEmpty()) open(b.currentRow().get(b.col));
          } else detailAction();
        }
        break;
      case GRID:
      case FAV:
        gridKey(dx, dy, ok);
        break;
      case LOGIN:
        b.choice = Math.max(0, Math.min(1, b.choice + dx + dy));
        if (ok) {
          if (b.choice == 0) signIn();
          else {
            returnTo = HOME;
            leaveLogin();
          }
        }
        break;
      case SET:
        hub.settingsKey(dx, dy, ok);
        break;
      case GUIDE:
      case SOCIAL:
        if (socialActive()) community.key(dx, dy, ok);
        else hub.paneKey(dx, dy, ok);
        break;
      case PHOTO:
        b.photo = Math.floorMod(b.photo + dx, b.detail.shots.size());
        if (ok) back();
        break;
      case SHOP:
        if (ok) back();
        break;
      case ABOUT:
        b.scroll =
            Math.max(
                0,
                Math.min(
                    b.scroll + dy * 130,
                    Math.max(
                        0, (b.detail.desc.length() + b.detail.extras.length()) / 80 * 28 + 265)));
        break;
    }
    b.invalidate();
  }

  static int mask(int k) {
    switch (k) {
      case KEYCODE_BUTTON_MODE:
        return 2;
      case KEYCODE_BUTTON_START:
        return 4;
      case KEYCODE_BUTTON_SELECT:
        return 8;
      case KEYCODE_DPAD_CENTER:
      case KEYCODE_BUTTON_A:
        return 16;
      case KEYCODE_BUTTON_B:
        return 32;
      case KEYCODE_BUTTON_X:
        return 64;
      case KEYCODE_BUTTON_Y:
        return 128;
      case KEYCODE_DPAD_UP:
        return 256;
      case KEYCODE_DPAD_DOWN:
        return 512;
      case KEYCODE_DPAD_LEFT:
        return 1024;
      case KEYCODE_DPAD_RIGHT:
        return 2048;
      case KEYCODE_BUTTON_L1:
        return 4096;
      case KEYCODE_BUTTON_R1:
        return 8192;
      case KEYCODE_BUTTON_THUMBL:
        return 16384;
      case KEYCODE_BUTTON_THUMBR:
        return 32768;
      default:
        return 0;
    }
  }

  public boolean dispatchKeyEvent(KeyEvent event) {
    int k = event.getKeyCode();
    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
    if (k == KEYCODE_BACK
        || k == KEYCODE_ESCAPE
        || k == KEYCODE_MENU
        || (k == KEYCODE_BUTTON_B && b.page != PLAY)) {
      if (down && event.getRepeatCount() == 0) back();
      return true;
    }
    if (b.page == PLAY && stream != null) {
      Wire w = stream.wire;
      int v = mask(k);
      if (v != 0 || k == KEYCODE_BUTTON_L2 || k == KEYCODE_BUTTON_R2) {
        if (v != 0) w.buttons = down ? w.buttons | v : w.buttons & ~v;
        else w.axes[k == KEYCODE_BUTTON_L2 ? 4 : 5] = down ? 1 : 0;
        w.changed = true;
        w.tick();
        return true;
      }
    }
    if (k == KEYCODE_BUTTON_L1 || k == KEYCODE_BUTTON_R1) {
      if (lounge.open()) return true;
      if (down && (b.page == GUIDE || b.page == SOCIAL))
        hub.tab(Math.floorMod(hub.guideTab + (k == KEYCODE_BUTTON_L1 ? -1 : 1), 4));
      if (down && (b.page == GRID || b.page == FAV)) changePage(k == KEYCODE_BUTTON_L1 ? -1 : 1);
      return true;
    }
    int dx = k == KEYCODE_DPAD_LEFT ? -1 : k == KEYCODE_DPAD_RIGHT ? 1 : 0,
        dy = k == KEYCODE_DPAD_UP ? -1 : k == KEYCODE_DPAD_DOWN ? 1 : 0;
    boolean ok =
        k == KEYCODE_DPAD_CENTER
            || k == KEYCODE_BUTTON_A
            || k == KEYCODE_ENTER
            || k == KEYCODE_NUMPAD_ENTER;
    if (ok || dx != 0 || dy != 0) {
      if (down && (!ok || event.getRepeatCount() == 0)) key(dx, dy, ok);
      return true;
    }
    return super.dispatchKeyEvent(event);
  }

  long lastMove;
  float lastX, lastY;
  boolean mouseSeen;

  public boolean dispatchGenericMotionEvent(MotionEvent e) {
    if (e.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
      float hx = e.getAxisValue(15), hy = e.getAxisValue(16);
      if (stream != null && b.page == PLAY) {
        Wire w = stream.wire;
        w.hat = (hx < -.5 ? 1024 : hx > .5 ? 2048 : 0) | (hy < -.5 ? 256 : hy > .5 ? 512 : 0);
        w.axes[0] = e.getX();
        w.axes[1] = -e.getY();
        w.axes[2] = e.getAxisValue(11);
        w.axes[3] = -e.getAxisValue(14);
        w.axes[4] = Math.max(e.getAxisValue(17), e.getAxisValue(23));
        w.axes[5] = Math.max(e.getAxisValue(18), e.getAxisValue(22));
        w.changed = true;
        return true;
      }
      if (SystemClock.elapsedRealtime() - lastMove > 175
          && (Math.abs(e.getX()) > .65 || Math.abs(e.getY()) > .65)) {
        lastMove = SystemClock.elapsedRealtime();
        if (Math.abs(e.getX()) > Math.abs(e.getY())) key(e.getX() > 0 ? 1 : -1, 0, false);
        else key(0, e.getY() > 0 ? 1 : -1, false);
      }
      return true;
    }
    if (stream != null && b.page == PLAY && e.isFromSource(InputDevice.SOURCE_MOUSE)) {
      Wire w = stream.wire;
      if (mouseSeen) {
        w.dx += (int) (e.getX() - lastX);
        w.dy += (int) (e.getY() - lastY);
      }
      mouseSeen = true;
      lastX = e.getX();
      lastY = e.getY();
      w.mouse = e.getButtonState();
      w.wheel += (int) (120 * e.getAxisValue(9));
      w.moved = true;
      return true;
    }
    return super.dispatchGenericMotionEvent(e);
  }
}
