package dev.snowyland;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class SnowyPortalLogic {
    private static final int PORTAL_WIDTH = 2;
    private static final int PORTAL_HEIGHT = 3;

    private SnowyPortalLogic() {}

    public static void initialize() {
        ServerTickEvents.END_LEVEL_TICK.register(SnowyPortalLogic::tick);
    }

    private static void tick(ServerLevel level) {
        // Generate deterministic floating islands near players in the frozen dimension.
        // Running periodically keeps the work bounded and avoids a custom chunk generator.
        if (level.dimension().equals(SnowyLand.FROZEN_LEVEL) && level.getGameTime() % 100L == 0L) {
            for (ServerPlayer player : List.copyOf(level.players())) {
                generateNearbyIslands(level, player.blockPosition());
            }
        }
        // Actual thrown snowballs only; dropped item entities do not activate the frame.
        List<Snowball> projectiles = new ArrayList<>(
                level.getEntities(EntityType.SNOWBALL, snowball -> snowball.isAlive())
        );
        for (Snowball snowball : projectiles) {
            if (!snowball.isAlive()) continue;
            Frame frame = findFrameForProjectile(level, snowball);
            if (frame != null) {
                snowball.discard();
                activateFrame(level, frame);
            }
        }

        // Validate portals close to players. This also cleans up the remaining portal
        // blocks if any frame block is broken or one portal block is removed.
        for (ServerPlayer player : List.copyOf(level.players())) {
            cleanNearbyPortals(level, player.blockPosition(), 6);

            if (player.isOnPortalCooldown()
                    || !level.getBlockState(player.blockPosition()).is(SnowyBlocks.FROST_PORTAL)) {
                continue;
            }

            boolean returning = level.dimension().equals(SnowyLand.FROZEN_LEVEL);
            ServerLevel target = level.getServer().getLevel(
                    returning ? Level.OVERWORLD : SnowyLand.FROZEN_LEVEL
            );
            if (target == null) continue;

            BlockPos floor = findSafeLanding(target);
            BlockPos portalBase = floor.above();
            if (!createPortal(target, portalBase)) continue;

            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.9F, 0.65F);
            player.teleportTo(
                    target,
                    portalBase.getX() + 2.5,
                    portalBase.getY(),
                    portalBase.getZ() + 1.0,
                    java.util.Set.of(),
                    player.getYRot(),
                    player.getXRot(),
                    true
            );
            target.playSound(null, portalBase, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.9F, 0.85F);
            player.setPortalCooldown(80);
        }
    }

    private static void cleanNearbyPortals(ServerLevel level, BlockPos center, int radius) {
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius)
        )) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(SnowyBlocks.FROST_PORTAL)) continue;

            Direction.Axis axis = state.getValue(SnowyPortalBlock.AXIS);
            BlockPos base = findPortalBase(level, pos, axis);
            if (base != null && !isCompletePortal(level, base, axis)) {
                clearPortalCells(level, base, axis);
            }
        }
    }

    private static BlockPos findPortalBase(ServerLevel level, BlockPos around, Direction.Axis axis) {
        BlockPos best = null;
        int bestCount = 0;
        for (int dy = -3; dy <= 1; dy++) {
            for (int dw = -2; dw <= 1; dw++) {
                BlockPos base = axis == Direction.Axis.X
                        ? around.offset(0, dy, dw)
                        : around.offset(dw, dy, 0);
                int count = portalCellCount(level, base, axis);
                if (count > bestCount) {
                    best = base;
                    bestCount = count;
                }
            }
        }
        return best;
    }

    private static int portalCellCount(ServerLevel level, BlockPos base, Direction.Axis axis) {
        int count = 0;
        for (int y = 0; y < PORTAL_HEIGHT; y++) {
            for (int w = 0; w < PORTAL_WIDTH; w++) {
                if (level.getBlockState(offset(base, axis, y, w)).is(SnowyBlocks.FROST_PORTAL)) count++;
            }
        }
        return count;
    }

    private static boolean containsPortalCell(ServerLevel level, BlockPos base, Direction.Axis axis) {
        return portalCellCount(level, base, axis) > 0;
    }

    private static boolean isCompletePortal(ServerLevel level, BlockPos base, Direction.Axis axis) {
        for (int y = -1; y <= PORTAL_HEIGHT; y++) {
            for (int w = -1; w <= PORTAL_WIDTH; w++) {
                boolean edge = y == -1 || y == PORTAL_HEIGHT || w == -1 || w == PORTAL_WIDTH;
                BlockPos pos = offset(base, axis, y, w);
                if (edge) {
                    if (!level.getBlockState(pos).is(Blocks.SNOW_BLOCK)) return false;
                } else if (!level.getBlockState(pos).is(SnowyBlocks.FROST_PORTAL)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void clearPortalCells(ServerLevel level, BlockPos base, Direction.Axis axis) {
        for (int y = 0; y < PORTAL_HEIGHT; y++) {
            for (int w = 0; w < PORTAL_WIDTH; w++) {
                BlockPos pos = offset(base, axis, y, w);
                if (level.getBlockState(pos).is(SnowyBlocks.FROST_PORTAL)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static BlockPos offset(BlockPos base, Direction.Axis axis, int y, int width) {
        return axis == Direction.Axis.X
                ? base.offset(0, y, width)
                : base.offset(width, y, 0);
    }

    private static BlockPos findSafeLanding(ServerLevel level) {
        // Search around the world's actual spawn instead of scanning millions of blocks
        // from Y=max to min for every teleport.
        BlockPos spawn = level.getSharedSpawnPos();
        for (int radius = 0; radius <= 32; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = spawn.getX() + dx;
                    int z = spawn.getZ() + dz;
                    int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    BlockPos floor = new BlockPos(x, surfaceY - 1, z);
                    if (floor.getY() <= level.getMinY() || floor.getY() >= level.getMaxY() - 4) continue;
                    if (level.getBlockState(floor).isSolid()
                            && level.getBlockState(floor.above()).isAir()
                            && level.getBlockState(floor.above(2)).isAir()
                            && level.getBlockState(floor.above(3)).isAir()) {
                        return floor;
                    }
                }
            }
        }
        return new BlockPos(spawn.getX(), Math.max(level.getMinY() + 2, 64), spawn.getZ());
    }

    private static void generateNearbyIslands(ServerLevel level, BlockPos playerPos) {
        int playerChunkX = playerPos.getX() >> 4;
        int playerChunkZ = playerPos.getZ() >> 4;
        for (int cx = playerChunkX - 2; cx <= playerChunkX + 2; cx++) {
            for (int cz = playerChunkZ - 2; cz <= playerChunkZ + 2; cz++) {
                long seed = level.getSeed() ^ (cx * 341873128712L) ^ (cz * 132897987541L);
                Random random = new Random(seed);
                if (random.nextInt(4) != 0) continue;
                int x = cx * 16 + 8;
                int z = cz * 16 + 8;
                int y = 185 + random.nextInt(65);
                int rx = 3 + random.nextInt(8);
                int rz = 3 + random.nextInt(8);
                int depth = 2 + Math.max(rx, rz) / 3;
                int rise = 2 + Math.max(rx, rz) / 4;

                // The center block doubles as a persistent marker, so reloading a chunk
                // never creates a second island at the same coordinates.
                if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) continue;

                boolean clear = true;
                for (int dx = -rx; dx <= rx && clear; dx++) {
                    for (int dz = -rz; dz <= rz && clear; dz++) {
                        for (int dy = -depth; dy <= rise; dy++) {
                            BlockPos check = new BlockPos(x + dx, y + dy, z + dz);
                            if (!level.getBlockState(check).isAir()) {
                                clear = false;
                                break;
                            }
                        }
                    }
                }
                if (!clear) continue;

                for (int dx = -rx; dx <= rx; dx++) {
                    for (int dz = -rz; dz <= rz; dz++) {
                        double radial = 1.0D - (double) dx * dx / (rx * rx)
                                - (double) dz * dz / (rz * rz);
                        if (radial <= 0.0D) continue;
                        int bottom = (int) Math.floor(-depth * Math.sqrt(radial));
                        int top = (int) Math.ceil(rise * Math.sqrt(radial));
                        for (int dy = bottom; dy <= top; dy++) {
                            BlockPos place = new BlockPos(x + dx, y + dy, z + dz);
                            BlockState material;
                            if (dy == top) {
                                material = Blocks.SNOW_BLOCK.defaultBlockState();
                            } else if (dy >= top - 2) {
                                material = Blocks.DIRT.defaultBlockState();
                            } else {
                                material = Blocks.STONE.defaultBlockState();
                            }
                            level.setBlock(place, material, 3);
                        }
                    }
                }
                // A few frozen patches make the islands visually distinct.
                for (int i = 0; i < 3; i++) {
                    int ix = x + random.nextInt(rx * 2 + 1) - rx;
                    int iz = z + random.nextInt(rz * 2 + 1) - rz;
                    int iy = y + rise / 2;
                    BlockPos ice = new BlockPos(ix, iy, iz);
                    if (level.getBlockState(ice).is(Blocks.STONE)) {
                        level.setBlock(ice, Blocks.PACKED_ICE.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    private static Frame findFrameForProjectile(ServerLevel level, Snowball snowball) {
        var box = snowball.getBoundingBox().inflate(0.08);
        BlockPos around = snowball.blockPosition();
        for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos base = around.offset(dx, dy, dz);
                        if (!isEmptyFrameInterior(level, base, axis)) continue;
                        double plane = axis == Direction.Axis.X ? base.getX() + 0.5 : base.getZ() + 0.5;
                        boolean crosses = axis == Direction.Axis.X
                                ? box.minX <= plane && box.maxX >= plane
                                : box.minZ <= plane && box.maxZ >= plane;
                        boolean height = box.maxY > base.getY() && box.minY < base.getY() + PORTAL_HEIGHT;
                        boolean width = axis == Direction.Axis.X
                                ? box.maxZ > base.getZ() && box.minZ < base.getZ() + PORTAL_WIDTH
                                : box.maxX > base.getX() && box.minX < base.getX() + PORTAL_WIDTH;
                        if (crosses && height && width) return new Frame(base, axis);
                    }
                }
            }
        }
        return null;
    }

    private static Frame findFrame(ServerLevel level, BlockPos around) {
        for (Direction.Axis axis : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos base = around.offset(dx, dy, dz);
                        if (isEmptyFrameInterior(level, base, axis)) return new Frame(base, axis);
                    }
                }
            }
        }
        return null;
    }

    private static boolean isEmptyFrameInterior(ServerLevel level, BlockPos base, Direction.Axis axis) {
        for (int y = -1; y <= PORTAL_HEIGHT; y++) {
            for (int w = -1; w <= PORTAL_WIDTH; w++) {
                boolean edge = y == -1 || y == PORTAL_HEIGHT || w == -1 || w == PORTAL_WIDTH;
                BlockPos pos = offset(base, axis, y, w);
                if (edge) {
                    if (!level.getBlockState(pos).is(Blocks.SNOW_BLOCK)) return false;
                } else if (!level.getBlockState(pos).isAir()
                        && !level.getBlockState(pos).is(SnowyBlocks.FROST_PORTAL)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void activateFrame(ServerLevel level, Frame frame) {
        BlockState portal = SnowyBlocks.FROST_PORTAL.defaultBlockState()
                .setValue(SnowyPortalBlock.AXIS, frame.axis());
        for (int y = 0; y < PORTAL_HEIGHT; y++) {
            for (int w = 0; w < PORTAL_WIDTH; w++) {
                level.setBlock(offset(frame.base(), frame.axis(), y, w), portal, 3);
            }
        }
        level.playSound(null, frame.base(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 1.0F, 0.7F);
    }

    // base is the bottom-left block of the 2x3 portal opening.
    private static boolean createPortal(ServerLevel level, BlockPos base) {
        Direction.Axis axis = Direction.Axis.X;
        if (!isClearForGeneratedFrame(level, base, axis)) return false;

        for (int y = -1; y <= PORTAL_HEIGHT; y++) {
            for (int w = -1; w <= PORTAL_WIDTH; w++) {
                boolean edge = y == -1 || y == PORTAL_HEIGHT || w == -1 || w == PORTAL_WIDTH;
                if (edge) {
                    level.setBlock(offset(base, axis, y, w), Blocks.SNOW_BLOCK.defaultBlockState(), 3);
                }
            }
        }

        BlockState portal = SnowyBlocks.FROST_PORTAL.defaultBlockState()
                .setValue(SnowyPortalBlock.AXIS, axis);
        for (int y = 0; y < PORTAL_HEIGHT; y++) {
            for (int w = 0; w < PORTAL_WIDTH; w++) {
                level.setBlock(offset(base, axis, y, w), portal, 3);
            }
        }
        return true;
    }

    private static boolean isClearForGeneratedFrame(ServerLevel level, BlockPos base, Direction.Axis axis) {
        for (int y = -1; y <= PORTAL_HEIGHT; y++) {
            for (int w = -1; w <= PORTAL_WIDTH; w++) {
                BlockPos pos = offset(base, axis, y, w);
                BlockState state = level.getBlockState(pos);
                if (y == -1) {
                    // The generated frame's bottom row replaces the surface blocks.
                    if (!state.isSolid() && !state.isAir()
                            && !state.is(Blocks.SNOW_BLOCK)) return false;
                } else if (!state.isAir()
                        && !state.is(Blocks.SNOW_BLOCK)
                        && !state.is(SnowyBlocks.FROST_PORTAL)) {
                    return false;
                }
            }
        }
        return level.getBlockState(base.below()).isSolid()
                || level.getBlockState(offset(base, axis, 0, 0).below()).isSolid();
    }

    private record Frame(BlockPos base, Direction.Axis axis) {}
}
