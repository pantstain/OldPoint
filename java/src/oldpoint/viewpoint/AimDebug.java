package oldpoint.viewpoint;

import java.io.FileWriter;
import zombie.characters.IsoPlayer;
import zombie.characters.IsoZombie;
import zombie.iso.IsoWorld;
import me.zed_0xff.zombie_buddy.Patch;

/** Temporary: log native camera hits to Zomboid/Lua/OldPoint_aimdebug.txt whenever they change. */
public final class AimDebug {
    private static final int MAX_LINES = 1500;
    private static String last = "";
    private static int lines;

    private AimDebug() {}

    public static synchronized void hits(float[] hits, int count, int cursorX, int cursorY) {
        if (lines >= MAX_LINES) {
            return;
        }
        IsoPlayer player = IsoPlayer.getInstance();
        if (player == null || hits == null) {
            return;
        }
        StringBuilder key = new StringBuilder();
        StringBuilder text = new StringBuilder();
        key.append(count);
        text.append(String.format("player id=%d at %.2f,%.2f facing %.0f deg | cursor %d,%d | %d hit(s)",
                player.getID(), player.getX(), player.getY(),
                Math.toDegrees(Math.atan2(player.getForwardDirection().y, player.getForwardDirection().x)),
                cursorX, cursorY, count));
        for (int i = 0; i < Math.min(count, hits.length / 5); i++) {
            int id = (int) hits[i * 5];
            key.append('|').append(id).append(':').append((int) hits[i * 5 + 4]);
            text.append(String.format("%n   [%d] id=%d %s part=%.0f at %.2f,%.2f h=%.2f dist-from-player=%.2f",
                    i, id, describe(id, player), hits[i * 5 + 4], hits[i * 5 + 1], hits[i * 5 + 3],
                    hits[i * 5 + 2], Math.hypot(hits[i * 5 + 1] - player.getX(), hits[i * 5 + 3] - player.getY())));
        }
        if (key.toString().equals(last)) {
            return;
        }
        last = key.toString();
        write(text.toString());
    }

    /** Each shot: the cursor's target, every candidate the shot can land on, and its hit chance. */
    public static synchronized void fired(Object value) {
        if (!(value instanceof IsoPlayer player) || player != IsoPlayer.getInstance()) {
            return;
        }
        var controller = player.getBallisticsController();
        StringBuilder text = new StringBuilder("*** SHOT");
        if (controller != null) {
            float[] hits = controller.getCameraTargets();
            int count = Math.min(controller.getNumberOfCameraTargets(), hits.length / 5);
            text.append(" | cursor target ").append(count > 0 ? String.valueOf((int) hits[0]) : "none");
        }
        text.append(String.format(" | aim time %.1f", player.getAimingDelay()));
        var list = player.getHitInfoList();
        if (list.isEmpty()) {
            text.append(" | NOTHING can be hit");
        }
        for (var info : list) {
            var object = info.getObject();
            int id = object == null ? -1 : object.getID();
            text.append(String.format("%n   can hit id=%d chance=%d%% dist=%.2f camera=%b muzzle=%b", id, info.chance,
                    Math.sqrt(info.distSq), controller != null && controller.isCameraTarget(id),
                    controller != null && controller.isTarget(id)));
        }
        write(text.toString());
    }

    public static synchronized void landed(Object target, Object part) {
        int id = target instanceof zombie.characters.IsoGameCharacter c ? c.getID() : -1;
        write("   => HIT id=" + id + " on " + part);
    }

    public static synchronized void red(boolean red, int targetId) {
        write("   -> on target (red) = " + red + " for id " + targetId);
    }

    private static String describe(int id, IsoPlayer player) {
        if (id == player.getID()) {
            return "(THE PLAYER)";
        }
        var cell = IsoWorld.instance == null ? null : IsoWorld.instance.getCell();
        if (cell != null) {
            for (IsoZombie z : cell.getZombieList()) {
                if (z.getID() == id) {
                    boolean seen = !VisionSystem.active() || VisionSystem.visible(z, player);
                    return "(zombie" + (z.isDead() ? ", DEAD" : "") + (seen ? "" : ", NOT VISIBLE")
                            + String.format(" standing at %.2f,%.2f)", z.getX(), z.getY());
                }
            }
        }
        return "(not a live zombie: other character, corpse or object)";
    }

    private static void write(String line) {
        if (lines >= MAX_LINES) {
            return;
        }
        lines++;
        try (FileWriter out = new FileWriter(
                zombie.ZomboidFileSystem.instance.getCacheDir() + "/Lua/OldPoint_aimdebug.txt", lines > 1)) {
            out.write(line);
            out.write("\n");
        } catch (Exception error) {
            lines = MAX_LINES;
        }
    }

    @Patch(className = "zombie.CombatManager", methodName = "fireWeapon", strictMatch = false)
    public static final class FirePatch {
        @Patch.OnEnter
        public static void enter(@Patch.Argument(0) Object weapon, @Patch.Argument(1) Object owner) {
            AimDebug.fired(owner);
        }
    }
}
