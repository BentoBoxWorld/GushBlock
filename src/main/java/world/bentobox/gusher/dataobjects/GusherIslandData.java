package world.bentobox.gusher.dataobjects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.inventory.ItemStack;
import org.eclipse.jdt.annotation.NonNull;

import com.google.gson.annotations.Expose;

import world.bentobox.bentobox.database.objects.DataObject;
import world.bentobox.bentobox.database.objects.Table;

/**
 * Per-island Gusher state. Keyed by island id. See GUSHER_SPEC.md §6.
 *
 * @author tastybento
 */
@Table(name = "GusherIslandData")
public class GusherIslandData implements DataObject {

    @Expose
    private String uniqueId;

    /**
     * Lifetime eruption count for the island. Drives phase progression.
     */
    @Expose
    private long eruptionCount;

    /**
     * Index of the current phase in the phase list.
     */
    @Expose
    private int phaseIndex;

    /**
     * UUID of the island's bound sulfur cube entity, or null if none exists yet.
     */
    @Expose
    private UUID cubeId;

    /**
     * The cube's custom name, persisted as a backup in case the entity is lost.
     */
    @Expose
    private String cubeName;

    /**
     * The cube's plugin-tracked archetype (see cube/Archetype). Authoritative for
     * loot channel and behavior twists; vanilla visual state may lag behind.
     */
    @Expose
    private String cubeArchetype;

    /**
     * Epoch millis after which a lost/dead cube may respawn. 0 = not pending.
     */
    @Expose
    private long cubeRespawnAt;

    /**
     * Contents of the sticky cube's auto-collect stash.
     */
    @Expose
    private List<ItemStack> stickyStash = new ArrayList<>();

    /**
     * Sacrifice bias, loot channel name to points. Applies to the next eruption only.
     */
    @Expose
    private Map<String, Integer> pendingBias = new HashMap<>();

    /**
     * True if TNT has been fed and the next eruption is a jackpot.
     */
    @Expose
    private boolean jackpotArmed;

    /**
     * Epoch millis until which TNT feeding is on cooldown. 0 = no cooldown.
     */
    @Expose
    private long jackpotCooldownUntil;

    /**
     * True once the Nether keystone (obsidian) has been fed to the cube, opening
     * the nether loot channel. Persistent, one-way.
     */
    @Expose
    private boolean netherUnlocked;

    /**
     * True once the End keystone (purpur) has been fed to the cube, opening the
     * end loot channel. Persistent, one-way.
     */
    @Expose
    private boolean endUnlocked;

    public GusherIslandData(String uniqueId) {
        this.uniqueId = uniqueId;
    }

    @Override
    public String getUniqueId() {
        return uniqueId;
    }

    @Override
    public void setUniqueId(String uniqueId) {
        this.uniqueId = uniqueId;
    }

    /**
     * @return the lifetime eruption count
     */
    public long getEruptionCount() {
        return eruptionCount;
    }

    /**
     * @param eruptionCount the eruption count to set
     */
    public void setEruptionCount(long eruptionCount) {
        this.eruptionCount = eruptionCount;
    }

    /**
     * Increments the eruption count by one.
     * @return the new count
     */
    public long incrementEruptionCount() {
        return ++eruptionCount;
    }

    /**
     * @return the current phase index
     */
    public int getPhaseIndex() {
        return phaseIndex;
    }

    /**
     * @param phaseIndex the phase index to set
     */
    public void setPhaseIndex(int phaseIndex) {
        this.phaseIndex = phaseIndex;
    }

    /**
     * @return the cube entity UUID, or null
     */
    public UUID getCubeId() {
        return cubeId;
    }

    /**
     * @param cubeId the cube entity UUID to set
     */
    public void setCubeId(UUID cubeId) {
        this.cubeId = cubeId;
    }

    /**
     * @return the cube's name, or empty string
     */
    @NonNull
    public String getCubeName() {
        return cubeName == null ? "" : cubeName;
    }

    /**
     * @param cubeName the cube name to set
     */
    public void setCubeName(String cubeName) {
        this.cubeName = cubeName;
    }

    /**
     * @return the plugin-tracked cube archetype name, or empty string for unfed
     */
    @NonNull
    public String getCubeArchetype() {
        return cubeArchetype == null ? "" : cubeArchetype;
    }

    /**
     * @param cubeArchetype the archetype name to set
     */
    public void setCubeArchetype(String cubeArchetype) {
        this.cubeArchetype = cubeArchetype;
    }

    /**
     * @return epoch millis after which the cube may respawn; 0 if not pending
     */
    public long getCubeRespawnAt() {
        return cubeRespawnAt;
    }

    /**
     * @param cubeRespawnAt epoch millis after which the cube may respawn
     */
    public void setCubeRespawnAt(long cubeRespawnAt) {
        this.cubeRespawnAt = cubeRespawnAt;
    }

    /**
     * @return the sticky stash contents (mutable)
     */
    @NonNull
    public List<ItemStack> getStickyStash() {
        if (stickyStash == null) {
            stickyStash = new ArrayList<>();
        }
        return stickyStash;
    }

    /**
     * @param stickyStash the sticky stash contents to set
     */
    public void setStickyStash(List<ItemStack> stickyStash) {
        this.stickyStash = stickyStash;
    }

    /**
     * @return the pending sacrifice bias map (mutable), channel name to points
     */
    @NonNull
    public Map<String, Integer> getPendingBias() {
        if (pendingBias == null) {
            pendingBias = new HashMap<>();
        }
        return pendingBias;
    }

    /**
     * @param pendingBias the bias map to set
     */
    public void setPendingBias(Map<String, Integer> pendingBias) {
        this.pendingBias = pendingBias;
    }

    /**
     * @return true if the next eruption is a jackpot
     */
    public boolean isJackpotArmed() {
        return jackpotArmed;
    }

    /**
     * @param jackpotArmed whether the next eruption is a jackpot
     */
    public void setJackpotArmed(boolean jackpotArmed) {
        this.jackpotArmed = jackpotArmed;
    }

    /**
     * @return epoch millis until which TNT feeding is blocked; 0 = none
     */
    public long getJackpotCooldownUntil() {
        return jackpotCooldownUntil;
    }

    /**
     * @param jackpotCooldownUntil epoch millis until which TNT feeding is blocked
     */
    public void setJackpotCooldownUntil(long jackpotCooldownUntil) {
        this.jackpotCooldownUntil = jackpotCooldownUntil;
    }

    /**
     * @return true if the Nether loot channel has been unlocked (obsidian keystone)
     */
    public boolean isNetherUnlocked() {
        return netherUnlocked;
    }

    /**
     * @param netherUnlocked whether the Nether loot channel is unlocked
     */
    public void setNetherUnlocked(boolean netherUnlocked) {
        this.netherUnlocked = netherUnlocked;
    }

    /**
     * @return true if the End loot channel has been unlocked (purpur keystone)
     */
    public boolean isEndUnlocked() {
        return endUnlocked;
    }

    /**
     * @param endUnlocked whether the End loot channel is unlocked
     */
    public void setEndUnlocked(boolean endUnlocked) {
        this.endUnlocked = endUnlocked;
    }

    /**
     * Loot channels that are locked (their entries cannot roll) until the
     * matching keystone is fed: {@code nether} until obsidian, {@code end}
     * until purpur.
     *
     * @return the set of locked channel names (possibly empty)
     */
    @NonNull
    public Set<String> getLockedChannels() {
        Set<String> locked = new HashSet<>();
        if (!netherUnlocked) {
            locked.add("nether");
        }
        if (!endUnlocked) {
            locked.add("end");
        }
        return locked;
    }
}
