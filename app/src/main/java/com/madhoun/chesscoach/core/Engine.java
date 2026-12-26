package com.madhoun.chesscoach.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Talks UCI to a Stockfish process. */
public final class Engine {
    public static final class Line {
        public int cp; public int mate; public int depth; public String[] pv = new String[0];
        /** One number for comparisons, from the side to move. */
        public int value() { return mate == 0 ? cp : mate > 0 ? 30000 - mate : -30000 - mate; }
    }
    public interface Abort { boolean now(); }

    private final Process proc;
    private final OutputStream out;
    private final LinkedBlockingQueue<String> in = new LinkedBlockingQueue<>();
    private int multi = 1;
    private String chosen;

    public Engine(int threads, String... cmd) throws IOException {
        proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        out = proc.getOutputStream();
        final BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()));
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { for (String s; (s = r.readLine()) != null; ) in.add(s); } catch (IOException ignored) { }
                in.add("\u0000dead");
            }
        }, "engine-out");
        t.setDaemon(true);
        t.start();
        send("uci"); await("uciok");
        send("setoption name Threads value " + threads);
        send("setoption name Hash value 64");
        send("isready"); await("readyok");
    }

    private void send(String s) throws IOException { out.write((s + "\n").getBytes()); out.flush(); }

    private void await(String token) throws IOException {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            String s = poll();
            if (s != null && s.startsWith(token)) return;
        }
        throw new IOException("engine did not answer");
    }

    private String poll() throws IOException {
        try {
            String s = in.poll(60, TimeUnit.MILLISECONDS);
            if (s != null && s.equals("\u0000dead")) throw new IOException("engine stopped");
            return s;
        } catch (InterruptedException e) { throw new IOException("interrupted"); }
    }

    /** One move played at a limited rating. Returns null if abort asked to stop. */
    public String weak(String fen, int elo, int millis, Abort abort) throws IOException {
        send("setoption name UCI_Elo value " + Math.max(1320, Math.min(3190, elo)));
        send("setoption name UCI_LimitStrength value true");
        List<Line> l = search(fen, 1, millis, abort);
        send("setoption name UCI_LimitStrength value false");
        return l == null ? null : chosen;
    }

    /** Best lines first. Returns null if abort asked to stop. */
    public List<Line> search(String fen, int lines, int millis, Abort abort) throws IOException {
        if (lines != multi) { send("setoption name MultiPV value " + lines); multi = lines; }
        send("position fen " + fen);
        send("go movetime " + millis);
        Line[] best = new Line[lines];
        boolean stopped = false;
        long end = System.currentTimeMillis() + millis + 8000;
        while (true) {
            String s = poll();
            if (!stopped && abort != null && abort.now()) { stopped = true; send("stop"); }
            if (System.currentTimeMillis() > end) throw new IOException("engine timed out");
            if (s == null) continue;
            if (s.startsWith("bestmove")) { chosen = s.split(" ")[1]; break; }
            if (s.startsWith("info") && s.contains(" pv ") && !s.contains("bound")) parse(s, best);
        }
        if (stopped) return null;
        List<Line> l = new ArrayList<>();
        for (Line x : best) if (x != null) l.add(x);
        return l;
    }

    private static void parse(String s, Line[] best) {
        String[] t = s.split(" +");
        Line l = new Line(); int k = 1;
        for (int i = 1; i < t.length - 1; i++) {
            if (t[i].equals("depth")) l.depth = Integer.parseInt(t[i + 1]);
            else if (t[i].equals("multipv")) k = Integer.parseInt(t[i + 1]);
            else if (t[i].equals("cp")) l.cp = Integer.parseInt(t[i + 1]);
            else if (t[i].equals("mate")) l.mate = Integer.parseInt(t[i + 1]);
            else if (t[i].equals("pv")) { l.pv = java.util.Arrays.copyOfRange(t, i + 1, t.length); break; }
        }
        if (k <= best.length) best[k - 1] = l;
    }

    public boolean alive() { return proc.isAlive(); }

    public void close() { try { send("quit"); } catch (IOException ignored) { } proc.destroy(); }
}
