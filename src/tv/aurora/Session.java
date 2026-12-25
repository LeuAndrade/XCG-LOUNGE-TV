package tv.aurora;

import static tv.aurora.Net.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;

class Session {
  interface View {
    void progress(String phase, int position, int seconds);

    void offerReady();

    void answer(String sdp);

    void candidates(JSONArray ice);

    void error(String reason);
  }

  final View ui;
  final Account account;
  final int height, width, rate, fps;
  final boolean en;
  final ScheduledExecutorService work = Executors.newScheduledThreadPool(2);
  volatile String root = "", token = "", url = "";
  volatile boolean stopped;
  final AtomicBoolean removed = new AtomicBoolean();

  Session(Account a, View ui, int height, int rate, int fps, boolean en) {
    this.account = a;
    this.ui = ui;
    this.height = height;
    this.width = height * 16 / 9;
    this.rate = rate;
    this.fps = fps;
    this.en = en;
  }

  interface Job {
    void run() throws Exception;
  }

  void submit(Job job) {
    if (stopped) return;
    try {
      work.execute(
          () -> {
            try {
              if (!stopped) job.run();
            } catch (Exception e) {
              if (!stopped) ui.error(Net.error(e));
            } finally {
              if (stopped) remove();
            }
          });
    } catch (RejectedExecutionException ignored) {
    }
  }

  static String checked(String link) throws Exception {
    URL u = new URL(link);
    if (!"https".equals(u.getProtocol())
        || !u.getHost().endsWith(".xboxlive.com")
        || u.getUserInfo() != null) throw new IOException("Servidor inválido");
    return link.replaceAll("/+$", "");
  }

  JSONObject call(String path, Object body) throws Exception {
    if (stopped) throw new InterruptedException();
    return json(
        url + "/" + path,
        body,
        "Authorization",
        "Bearer " + token,
        "x-gssv-client",
        "XboxComBrowser");
  }

  static int[] queue(JSONObject v) {
    JSONObject d = sub(v, "waitingDetails");
    int pos =
        v.optInt(
            "position",
            v.optInt("queuePosition", d.optInt("position", d.optInt("positionInQueue", -1))));
    int sec =
        v.optInt(
            "estimatedTotalWaitTimeInSeconds",
            v.optInt(
                "estimatedWaitInSeconds",
                d.optInt(
                    "estimatedWaitInSeconds", d.optInt("estimatedTotalWaitTimeInSeconds", -1))));
    if (sec < 0 && v.has("estimatedAllocationTimeInSeconds"))
      sec =
          v.optInt("estimatedAllocationTimeInSeconds")
              + v.optInt("estimatedProvisioningTimeInSeconds");
    return new int[] {pos, sec};
  }

  volatile String serverName = "";
  volatile Regions offered;

  void start(String id) {
    submit(
        () -> {
          JSONObject auth = account.cloud();
          token = auth.getString("gsToken");
          offered = new Regions(auth);
          Regions.Site site = offered.resolve(account.p.getString("server", ""), en);
          root = site.base;
          serverName = site.name;
          String os = height == 720 ? "android" : height == 1440 ? "tizen" : "windows";
          JSONObject env =
              obj(
                  "clientAppId",
                  "www.xbox.com",
                  "clientAppType",
                  "browser",
                  "clientAppVersion",
                  "29.9.35",
                  "clientSdkVersion",
                  "10.6.8",
                  "httpEnvironment",
                  "prod",
                  "sdkInstallId",
                  "");
          JSONObject dev =
              obj(
                  "hw",
                  obj(
                      "make",
                      "Android",
                      "model",
                      "TV",
                      "platformType",
                      "desktop",
                      "sdktype",
                      "web"),
                  "os",
                  obj("name", os, "ver", "1.0", "platform", "desktop"),
                  "displayInfo",
                  obj(
                      "dimensions",
                      obj("widthInPixels", width, "heightInPixels", height),
                      "pixelDensity",
                      obj("dpiX", 1, "dpiY", 1)));
          JSONObject prefs =
              obj(
                  "nanoVersion",
                  "V3;WebrtcTransport.dll",
                  "enableTextToSpeech",
                  false,
                  "highContrast",
                  0,
                  "locale",
                  Languages.locale(en),
                  "useIceConnection",
                  false,
                  "timezoneOffsetMinutes",
                  -TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000,
                  "sdkType",
                  "web",
                  "osName",
                  os);
          if (stopped) return;
          JSONObject response =
              json(
                  root + "/v5/sessions/cloud/play",
                  obj(
                      "clientSessionId",
                      "",
                      "titleId",
                      id,
                      "systemUpdateGroup",
                      "",
                      "settings",
                      prefs,
                      "serverId",
                      "",
                      "fallbackRegionNames",
                      new JSONArray()),
                  "Authorization",
                  "Bearer " + token,
                  "X-MS-Device-Info",
                  obj("appInfo", obj("env", env), "dev", dev).toString(),
                  "x-gssv-client",
                  "XboxComBrowser");
          String path = response.getString("sessionPath");
          url = checked(new URL(new URL(root + "/"), path).toString());
          long last = 0;
          boolean sent = false;
          int prev = -1;
          long lastQueue = System.currentTimeMillis();
          while (!stopped) {
            JSONObject s = call("state", null);
            String state = val(s, "state");
            if (!val(s, "transferUri").isEmpty())
              url =
                  checked(
                      new URL(new URL(checked(s.getString("transferUri")) + "/"), path).toString());
            if (state.equals("Provisioned")) break;
            if (state.equals("WaitingForResources")) lastQueue = System.currentTimeMillis();
            else if (System.currentTimeMillis() - lastQueue > 150000)
              throw new IOException("Xbox • timeout");
            if (state.equals("Failed") || state.equals("Ended") || state.contains("AdRequired"))
              throw new IOException("Xbox • " + state + " " + val(sub(s, "errorDetails"), "code"));
            if (state.equals("ReadyToConnect") && !sent) {
              call("connect", obj("userToken", account.transfer()));
              sent = true;
            }
            int[] q = queue(s);
            if (state.equals("WaitingForResources")
                && q[1] < 0
                && System.currentTimeMillis() - last > 15000) {
              last = System.currentTimeMillis();
              try {
                int[] w =
                    queue(
                        json(
                            root + "/v1/waittime/" + enc(id),
                            null,
                            "Authorization",
                            "Bearer " + token));
                prev = w[1];
                if (q[0] < 0) q[0] = w[0];
              } catch (Exception ignored) {
              }
            }
            ui.progress(state, q[0], q[1] < 0 ? prev : q[1]);
            Thread.sleep(1500);
          }
          if (stopped) return;
          ui.progress("Provisioned", -1, -1);
          // Cloud sessions negotiate directly. The console configuration endpoint is optional.
          ui.offerReady();
          work.scheduleWithFixedDelay(
              () -> {
                try {
                  call("keepalive", obj());
                } catch (Exception ignored) {
                }
              },
              20,
              20,
              TimeUnit.SECONDS);
        });
  }

  String exchange(String type, JSONObject data) throws Exception {
    JSONObject res = call(type, data);
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(26);
    for (int i = 0; !stopped && System.nanoTime() < deadline; i++) {
      String code = val(sub(res, "errorDetails"), "code");
      if (!code.isEmpty() && !code.equals("0"))
        throw new IOException("Xbox • " + type + " • " + code);
      if (type.equals("sdp")) {
        String answer = Signal.sdp(res, 0);
        if (!answer.isEmpty()) return answer;
      } else {
        JSONArray remote = Signal.ice(res);
        if (remote.length() > 0) return remote.toString();
      }
      Thread.sleep(i < 10 ? 300 : 600);
      try {
        res = call(type, null);
      } catch (Failure e) {
        if (e.status != 429 && e.status != 408 && e.status < 500) throw e;
        Thread.sleep(750);
      } catch (SocketTimeoutException e) {
        if (System.nanoTime() > deadline)
          throw new IOException("Xbox • " + type + " • timeout HTTP");
      }
    }
    throw new IOException("Xbox • " + type + " timeout");
  }

  static String limit(String sdp, int rate, int fps) {
    StringBuilder result = new StringBuilder();
    boolean video = false;
    for (String line : sdp.split("\\r?\\n")) {
      if (line.startsWith("m=")) video = line.startsWith("m=video");
      if (video
          && (line.startsWith("b=AS:")
              || line.startsWith("b=TIAS:")
              || line.startsWith("a=framerate:"))) continue;
      result.append(line).append("\r\n");
      if (video && line.startsWith("c=")) {
        if (rate > 0) result.append("b=AS:").append(rate * 1000).append("\r\n");
        if (fps < 60) result.append("a=framerate:").append(fps).append("\r\n");
      }
    }
    return result.toString();
  }

  void offer(String sdp) {
    submit(
        () -> {
          JSONObject one = obj("minVersion", 1, "maxVersion", 1);
          JSONObject cfg =
              obj(
                  "chatConfiguration",
                  obj(
                      "bytesPerSample",
                      2,
                      "expectedClipDurationMs",
                      20,
                      "format",
                      obj("codec", "opus", "container", "webm"),
                      "numChannels",
                      1,
                      "sampleFrequencyHz",
                      24000),
                  "chat",
                  one,
                  "message",
                  one,
                  "control",
                  obj("minVersion", 1, "maxVersion", 3),
                  "input",
                  obj("minVersion", 1, "maxVersion", 8));
          ui.answer(
              exchange(
                  "sdp",
                  obj(
                      "messageType",
                      "offer",
                      "requestId",
                      "1",
                      "sdp",
                      limit(sdp, rate, fps),
                      "configuration",
                      cfg)));
        });
  }

  void ice(JSONArray candidates) {
    submit(
        () -> {
          JSONArray list = Signal.ice(candidates);
          if (list.length() == 0)
            throw new IOException(
                en
                    ? "WebRTC • no usable local ICE addresses"
                    : "WebRTC • nenhum endereço ICE local utilizável");
          String result;
          try {
            result = exchange("ice", obj("messageType", "iceCandidate", "candidate", list));
          } catch (Failure ex) {
            if (ex.status != 400 && ex.status != 422) throw ex;
            result = exchange("ice", Signal.outbound(list));
          }
          ui.candidates(new JSONArray(result));
        });
  }

  void remove() {
    if (!url.isEmpty() && removed.compareAndSet(false, true))
      try {
        http(url, "DELETE", null, "Authorization", "Bearer " + token);
      } catch (Exception ignored) {
      }
  }

  void stop() {
    if (stopped) return;
    stopped = true;
    work.shutdownNow();
    new Thread(this::remove).start();
  }
}
