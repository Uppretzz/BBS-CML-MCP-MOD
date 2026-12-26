package dev.bbsmcp.bbs;

import dev.bbsmcp.ToolException;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.regex.Pattern;

/**
 * Film access shared by all BBS tools. If the film is open in the BBS editor we edit that live object
 * (and save through the editor), otherwise we load from disk, edit and save through the film manager.
 * This is the same persistence path the editor uses in singleplayer.
 */
final class BbsFilms {
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_\\-]{1,64}(/[A-Za-z0-9_\\-]{1,64})*");

    static final class Ref {
        final String id;
        final Film film;
        final UIFilmPanel panel;   // non-null when the film is open in the editor
        Ref(String id, Film film, UIFilmPanel panel) { this.id = id; this.film = film; this.panel = panel; }
    }

    private BbsFilms() {}

    static void validateId(String id) throws ToolException {
        if (!VALID_ID.matcher(id).matches()) throw new ToolException("bad_args", "Film id may only contain letters, digits, _ - and /");
    }

    static Ref open(String id) throws ToolException {
        validateId(id);
        UIDashboard dash = BBSModClient.getDashboardIfCreated();   // peek never builds the UI
        if (dash != null) {
            UIFilmPanel panel = dash.getPanel(UIFilmPanel.class);
            if (panel != null && panel.getData() != null && id.equals(panel.getData().getId())) return new Ref(id, panel.getData(), panel);
        }
        Film f;
        try { f = BBSMod.getFilms().load(id); }
        catch (Throwable t) { throw new ToolException("film_manager_unavailable", "Film manager not ready (is a world open?): " + t); }
        if (f == null) throw new ToolException("not_found", "No film named " + id + ". Use bbs_list_projects or bbs_create_project.");
        return new Ref(id, f, null);
    }

    static void persist(Ref r) throws ToolException {
        if (r.panel != null) { r.panel.forceSave(); return; }
        boolean ok;
        try { ok = BBSMod.getFilms().save(r.id, r.film.toData().asMap()); }
        catch (Throwable t) { throw new ToolException("save_failed", String.valueOf(t)); }
        if (!ok) throw new ToolException("save_failed", "BBS refused to save " + r.id);
    }

    static void ensureReplayUids(Ref ref) throws ToolException {
        boolean changed = false;
        for (Replay replay : ref.film.replays.getList()) {
            if (replay.uid.get().isEmpty()) {
                replay.ensureUid();
                changed = true;
            }
        }
        if (changed) persist(ref);
    }

    static Replay replay(Film f, String uid) throws ToolException {
        for (Replay r : f.replays.getList()) if (uid.equals(r.uid.get())) return r;
        throw new ToolException("not_found", "No replay with uid " + uid + " (see bbs_list_replays)");
    }

    static KeyframeChannel<?> channel(Replay r, String name) throws ToolException {
        BaseValue v = r.keyframes.get(name);
        if (v instanceof KeyframeChannel<?> ch) return ch;
        throw new ToolException("bad_channel", "Unknown channel '" + name + "'. Examples: x, y, z, yaw, pitch, headYaw, bodyYaw");
    }
}
