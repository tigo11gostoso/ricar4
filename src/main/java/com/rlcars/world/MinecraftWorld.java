package com.rlcars.world;

import com.rlcars.physics.PhysicsWorld;
import com.rlcars.physics.V3;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Liga a física pura ao mundo do Minecraft (usa as caixas de colisão reais dos blocos: slabs, escadas, etc.). */
public final class MinecraftWorld implements PhysicsWorld {
    private final Level level;

    public MinecraftWorld(Level level) { this.level = level; }

    @Override
    public void boxes(V3 c, double r, List<double[]> out) {
        AABB box = new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
        for (VoxelShape shape : level.getBlockCollisions(null, box)) {
            shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> out.add(new double[]{x1, y1, z1, x2, y2, z2}));
        }
    }

    @Override
    public boolean loaded(V3 p) {
        return level.hasChunkAt(BlockPos.containing(p.x, p.y, p.z));
    }

    @Override
    public double minY() { return level.getMinBuildHeight() - 16.0; }

    @Override
    public boolean solid(V3 p) {
        BlockPos bp = BlockPos.containing(p.x, p.y, p.z);
        return !level.getBlockState(bp).getCollisionShape(level, bp).isEmpty();
    }

    /** Blocos de ouro funcionam como boost pads (recarregam o boost enquanto passas por cima). */
    @Override
    public boolean boostPad(V3 p) {
        return level.getBlockState(BlockPos.containing(p.x, p.y, p.z)).is(Blocks.GOLD_BLOCK);
    }
}
