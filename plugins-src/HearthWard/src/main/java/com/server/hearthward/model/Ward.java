package com.server.hearthward.model;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A protected enclosed building: fast AABB bounds + exact {@link BitSet} mask of protected voxels.
 * Bit index mapping matches {@code ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX)}.
 */
public final class Ward {

    private final String id;
    private final String name;
    private final UUID ownerUuid;
    private final String ownerName;
    private final String worldName;
    private final int minX, minY, minZ, maxX, maxY, maxZ;
    private final int sizeX, sizeY, sizeZ;
    private final BitSet voxels;
    private final int blockCount;
    private final int roomCount;
    private final long createdAt;
    private final Map<UUID, String> trusted;

    public Ward(String id, String name, UUID ownerUuid, String ownerName, String worldName,
                int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                BitSet voxels, int blockCount, int roomCount, long createdAt,
                Map<UUID, String> trusted) {
        this.id = id;
        this.name = name;
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.worldName = worldName;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.sizeX = maxX - minX + 1;
        this.sizeY = maxY - minY + 1;
        this.sizeZ = maxZ - minZ + 1;
        this.voxels = (BitSet) voxels.clone();
        this.blockCount = blockCount;
        this.roomCount = roomCount;
        this.createdAt = createdAt;
        this.trusted = new ConcurrentHashMap<>();
        if (trusted != null) {
            this.trusted.putAll(trusted);
        }
    }

    public String id() { return id; }
    public String name() { return name; }
    public UUID ownerUuid() { return ownerUuid; }
    public String ownerName() { return ownerName; }
    public String worldName() { return worldName; }
    public int minX() { return minX; }
    public int minY() { return minY; }
    public int minZ() { return minZ; }
    public int maxX() { return maxX; }
    public int maxY() { return maxY; }
    public int maxZ() { return maxZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
    public int blockCount() { return blockCount; }
    public int roomCount() { return roomCount; }
    public long createdAt() { return createdAt; }

    public BitSet copyVoxels() {
        return (BitSet) voxels.clone();
    }

    public Map<UUID, String> trustedView() {
        return Collections.unmodifiableMap(trusted);
    }

    public void addTrusted(UUID uuid, String playerName) {
        trusted.put(uuid, playerName);
    }

    public boolean removeTrustedByName(String playerName) {
        UUID found = null;
        for (Map.Entry<UUID, String> e : trusted.entrySet()) {
            if (e.getValue().equalsIgnoreCase(playerName)) {
                found = e.getKey();
                break;
            }
        }
        if (found != null) {
            trusted.remove(found);
            return true;
        }
        return false;
    }

    public boolean contains(int x, int y, int z) {
        if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
            return false;
        }
        return voxels.get(index(x, y, z));
    }

    private int index(int x, int y, int z) {
        return ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX);
    }

    public boolean overlaps(Ward other) {
        if (!this.worldName.equals(other.worldName)) {
            return false;
        }
        int ox1 = Math.max(this.minX, other.minX);
        int oy1 = Math.max(this.minY, other.minY);
        int oz1 = Math.max(this.minZ, other.minZ);
        int ox2 = Math.min(this.maxX, other.maxX);
        int oy2 = Math.min(this.maxY, other.maxY);
        int oz2 = Math.min(this.maxZ, other.maxZ);
        if (ox1 > ox2 || oy1 > oy2 || oz1 > oz2) {
            return false;
        }
        for (int y = oy1; y <= oy2; y++) {
            for (int z = oz1; z <= oz2; z++) {
                for (int x = ox1; x <= ox2; x++) {
                    if (this.contains(x, y, z) && other.contains(x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** True if this player may break/place/loot inside the ward (owner, trusted, or superadmin). */
    public boolean canAccess(UUID uuid, String playerName, boolean hasBypass, String superadminName) {
        if (canManage(uuid, playerName, hasBypass, superadminName)) {
            return true;
        }
        return uuid != null && trusted.containsKey(uuid);
    }

    /** True if this player may remove the ward or change trusted players (owner or superadmin). */
    public boolean canManage(UUID uuid, String playerName, boolean hasBypass, String superadminName) {
        if (hasBypass) {
            return true;
        }
        if (superadminName != null && !superadminName.isBlank() && superadminName.equalsIgnoreCase(playerName)) {
            return true;
        }
        return uuid != null && uuid.equals(ownerUuid);
    }

    public BlockPos center() {
        return new BlockPos((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
    }

    /** Evenly subsampled outer-surface voxels of the ward for particle visualization. */
    public List<BlockPos> outlineSample(int maxPoints) {
        return outlineSample(minX, minY, minZ, maxX, maxY, maxZ, voxels, maxPoints);
    }

    public static List<BlockPos> outlineSample(int minX, int minY, int minZ,
                                               int maxX, int maxY, int maxZ,
                                               BitSet voxels, int maxPoints) {
        if (maxPoints <= 0) {
            return List.of();
        }
        int sx = maxX - minX + 1;
        int sz = maxZ - minZ + 1;
        List<BlockPos> surface = new ArrayList<>();
        for (int bit = voxels.nextSetBit(0); bit >= 0; bit = voxels.nextSetBit(bit + 1)) {
            int x = minX + bit % sx;
            int z = minZ + (bit / sx) % sz;
            int y = minY + bit / (sx * sz);
            boolean exposed = !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x + 1, y, z)
                    || !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x - 1, y, z)
                    || !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x, y + 1, z)
                    || !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x, y - 1, z)
                    || !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x, y, z + 1)
                    || !isSet(minX, minY, minZ, maxX, maxY, maxZ, sx, sz, voxels, x, y, z - 1);
            if (exposed) {
                surface.add(new BlockPos(x, y, z));
            }
        }
        if (surface.size() <= maxPoints) {
            return surface;
        }
        List<BlockPos> sampled = new ArrayList<>(maxPoints);
        double step = (double) surface.size() / maxPoints;
        for (int i = 0; i < maxPoints; i++) {
            sampled.add(surface.get((int) Math.floor(i * step)));
        }
        return sampled;
    }

    private static boolean isSet(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                 int sx, int sz, BitSet voxels, int x, int y, int z) {
        if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
            return false;
        }
        return voxels.get(((y - minY) * sz + (z - minZ)) * sx + (x - minX));
    }
}

