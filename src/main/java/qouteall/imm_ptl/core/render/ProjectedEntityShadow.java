package qouteall.imm_ptl.core.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Builds vanilla's circular entity shadow pieces from the destination world instead of the entity's own world.
 * Vanilla's shadow feature renderer draws the pieces, so the shadow render type keeps working with shader packs.
 */
@Environment(EnvType.CLIENT)
public class ProjectedEntityShadow {
    /**
     * Adds the shadow pieces centered on destPos.
     * The pow and the size are the unscaled vanilla values, and the portal scaling is applied here.
     */
    public static void extract(
        List<EntityRenderState.ShadowPiece> pieces, ClientLevel level,
        Vec3 destPos, float pow, float size, float scaling
    ) {
        float radius = Math.min(size * scaling, 32.0F);
        float depth = Math.min(pow / 0.5F - 1.0F, size) * scaling;
        double x = destPos.x;
        double y = destPos.y;
        double z = destPos.z;
        
        int minX = Mth.floor(x - radius);
        int maxX = Mth.floor(x + radius);
        int minY = Mth.floor(y - depth);
        int maxY = Mth.floor(y);
        int minZ = Mth.floor(z - radius);
        int maxZ = Mth.floor(z + radius);
        
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        
        for (int bz = minZ; bz <= maxZ; bz++) {
            for (int bx = minX; bx <= maxX; bx++) {
                pos.set(bx, 0, bz);
                ChunkAccess chunk = level.getChunk(pos);
                
                for (int by = minY; by <= maxY; by++) {
                    pos.setY(by);
                    // The darkening is measured in the entity's own scale.
                    float powerAtDepth = pow - (float) ((y - by) / scaling) * 0.5F;
                    extractPiece(pieces, level, chunk, pos, x, y, z, powerAtDepth);
                }
            }
        }
    }
    
    private static void extractPiece(
        List<EntityRenderState.ShadowPiece> pieces, ClientLevel level, ChunkAccess chunk,
        BlockPos.MutableBlockPos pos, double x, double y, double z, float powerAtDepth
    ) {
        BlockPos below = pos.below();
        BlockState belowState = chunk.getBlockState(below);
        if (belowState.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        
        int brightness = level.getMaxLocalRawBrightness(pos);
        if (brightness <= 3 || !belowState.isCollisionShapeFullBlock(chunk, below)) {
            return;
        }
        
        VoxelShape belowShape = belowState.getShape(chunk, below);
        if (belowShape.isEmpty()) {
            return;
        }
        
        float alpha = Math.clamp(
            powerAtDepth * 0.5F * Lightmap.getBrightness(level.dimensionType(), brightness), 0.0F, 1.0F
        );
        pieces.add(new EntityRenderState.ShadowPiece(
            (float) (pos.getX() - x), (float) (pos.getY() - y), (float) (pos.getZ() - z), belowShape, alpha
        ));
    }
}
