package com.madhoun.chesscoach;

import com.madhoun.chesscoach.core.Engine;
import com.madhoun.chesscoach.core.Maia;
import com.madhoun.chesscoach.core.Position;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Asks the engine the right questions about one position and words the answer. */
final class Analyst {
    static final class Advice {
        String eval, title, detail = "";
        final List<ArrowView.Mark> marks = new ArrayList<>();
    }

    /** Supplies the Maia network closest to a level. */
    interface Humans { Maia at(int level) throws IOException; }

    static String who(int level, int engine) {
        if (level >= Prefs.MAX && engine != 1) return "Stockfish, full power";
        return maia(level, engine) ? "Maia, human moves around " + Math.min(Maia.HIGH, level) : "Stockfish at " + Math.max(1320, level);
    }

    private static boolean maia(int level, int engine) { return engine == 1 || (engine == 0 && level <= Maia.HIGH); }

    /** Next move only, as fast as possible: no score, no threats, no alternatives, nothing on the opponent's turn. */
    static Advice lite(Engine en, Humans humans, int level, int kind, Position p, boolean whiteBottom, boolean userWhite, Engine.Abort abort) throws IOException {
        Advice a = new Advice();
        a.eval = "";
        if (p.legal().isEmpty()) { a.title = p.inCheck(p.white) ? "Checkmate" : "Stalemate, a draw"; return a; }
        if (p.white != userWhite) { a.title = "Their turn"; a.detail = "Waiting for the opponent. Is it your move? Tap Switch turn."; return a; }
        int m;
        if (maia(level, kind)) {
            int lv = Math.min(Maia.HIGH, level);
            m = Maia.choose(humans.at(lv).predict(p), p, lv, 1).get(0).move;
        } else if (level >= Prefs.MAX) {
            List<Engine.Line> l = en.search(p.fen(), 1, 150, abort);
            if (l == null) return null;
            m = l.isEmpty() ? -1 : p.parse(l.get(0).pv[0]);
        } else {
            String u = en.weak(p.fen(), level, 150, abort);
            if (u == null) return null;
            m = p.parse(u);
        }
        if (m < 0) throw new IOException("bad move");
        a.title = p.san(m);
        a.detail = who(level, kind);
        a.marks.add(mark(m, whiteBottom, Ui.BEST, .24f, null));
        return a;
    }

    static Advice of(Engine en, Humans humans, int level, int kind, boolean threats, Position p, boolean whiteBottom, boolean userWhite, int show, int lines, int ms, Engine.Abort abort) throws IOException {
        Advice a = new Advice();
        boolean mine = p.white == userWhite, full = level >= Prefs.MAX && kind != 1;
        if (p.legal().isEmpty()) {
            a.title = p.inCheck(p.white) ? (mine ? "Checkmate, you lost" : "Checkmate, you won") : "Stalemate, a draw";
            return a;
        }
        List<Engine.Line> best = en.search(p.fen(), mine && full ? lines : 1, (full && mine) || (!mine && threats) ? ms : Math.min(ms, 300), abort);
        if (best == null) return null;
        if (best.isEmpty()) throw new IOException("no answer");
        Engine.Line top = best.get(0);
        int m = p.parse(top.pv[0]);
        if (m < 0) throw new IOException("bad move");

        if (!mine && !threats) {                         // moves only: nothing on the opponent's turn
            a.eval = score(-top.cp, -top.mate);
            a.title = "Their turn";
            a.detail = "Waiting for the opponent. Is it your move? Tap Switch turn.";
            return a;
        }

        if (!mine) {
            a.eval = score(-top.cp, -top.mate);
            a.title = "They may play " + p.san(m);
            a.detail = "Their turn. " + line(p, top);
            a.marks.add(mark(m, whiteBottom, Ui.THREAT, .20f, null));
            return a;
        }

        a.eval = score(top.cp, top.mate);
        // below full power the moves come from a player of that level, Stockfish only keeps the score
        List<Integer> picks = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        if (full) {
            for (Engine.Line l : best) {
                int mv = p.parse(l.pv[0]);
                // hide alternatives that are clearly worse, they only distract
                if (mv < 0 || top.value() - l.value() > 200) continue;
                picks.add(mv);
                notes.add(score(l.cp, l.mate) + "   " + line(p, l));
            }
        } else if (maia(level, kind)) {
            int lv = Math.min(Maia.HIGH, level);
            for (Maia.Pick k : Maia.choose(humans.at(lv).predict(p), p, lv, lines)) {
                picks.add(k.move);
                notes.add(p.san(k.move) + "   " + Math.max(1, Math.round(k.share * 100)) + "% play this");
            }
        } else {
            String u = en.weak(p.fen(), level, ms, abort);
            if (u == null) return null;
            int mv = p.parse(u);
            picks.add(mv < 0 ? m : mv);
            notes.add(p.san(picks.get(0)));
        }
        m = picks.get(0);
        int threat = -1; Position q = null;
        if (threats && show != 2 && top.mate <= 0 && !p.inCheck(p.white)) {
            q = new Position(p);
            q.white = !q.white; q.ep = -1;
            if (q.sane() && !q.legal().isEmpty()) {
                List<Engine.Line> t = en.search(q.fen(), 1, Math.min(500, ms / 2), abort);
                if (t == null) return null;
                // a threat is a move that would really hurt if you ignored it
                if (!t.isEmpty() && top.value() + t.get(0).value() >= 150) threat = q.parse(t.get(0).pv[0]);
            }
        }
        String warn = threat < 0 ? "" : "Threat: " + q.san(threat);

        if (show == 2) {
            char pc = Character.toUpperCase(p.b[m & 63]);
            String n = pc == 'P' ? "pawn" : pc == 'N' ? "knight" : pc == 'B' ? "bishop" : pc == 'R' ? "rook" : pc == 'Q' ? "queen" : "king";
            a.title = "Look at this " + n;
            a.detail = who(level, kind) + "\nThe suggested move uses the circled piece.";
            a.marks.add(new ArrowView.Mark(Position.toSquare(m & 63, whiteBottom), -1, Ui.BRASS, 0, null));
            return a;
        }
        if (show == 1) {
            a.title = threat < 0 ? "No big threat" : warn;
            a.detail = "Your turn. Find your own move.";
        } else {
            a.title = p.san(m) + (warn.isEmpty() ? "" : "  |  " + warn);
            StringBuilder d = new StringBuilder();
            d.append(who(level, kind));
            for (int i = 0; i < picks.size(); i++) {
                d.append('\n').append(i + 1).append(".  ").append(notes.get(i));
                a.marks.add(mark(picks.get(i), whiteBottom, i == 0 ? Ui.BEST : Ui.ALT, i == 0 ? .24f : .15f, picks.size() > 1 ? "" + (i + 1) : null));
            }
            if (!warn.isEmpty()) d.append('\n').append(warn);
            a.detail = d.toString();
        }
        if (threat >= 0) a.marks.add(mark(threat, whiteBottom, Ui.THREAT, .15f, "!"));
        return a;
    }

    private static ArrowView.Mark mark(int m, boolean wb, int color, float w, String label) {
        return new ArrowView.Mark(Position.toSquare(m & 63, wb), Position.toSquare((m >> 6) & 63, wb), color, w, label);
    }

    private static String line(Position p, Engine.Line l) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < l.pv.length && i < 5; i++) {
            int m = p.parse(l.pv[i]);
            if (m < 0) break;
            if (i > 0) s.append(' ');
            s.append(p.san(m));
            p = p.after(m);
        }
        return s.toString();
    }

    static String score(int cp, int mate) {
        if (mate != 0) return (mate > 0 ? "M" : "-M") + Math.abs(mate);
        return String.format(Locale.US, "%+.1f", cp / 100f);
    }
}
