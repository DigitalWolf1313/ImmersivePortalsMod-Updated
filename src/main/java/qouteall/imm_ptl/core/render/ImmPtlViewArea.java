package qouteall.imm_ptl.core.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.ducks.IERenderSection;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.GcMonitor;
import qouteall.q_misc_util.Helper;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.LongConsumer;

@Environment(EnvType.CLIENT)
public class ImmPtlViewArea extends ViewArea {
    
    public static class Column {
        public long mark = 0;
        public RenderSection[] sections;
        
        public Column(RenderSection[] sections) {
            this.sections = sections;
        }
    }
    
    public static class Preset {
        public final RenderSection[] data;
        public long lastActiveTime = 0;
        
        public Preset(
            RenderSection[] data
        ) {
            this.data = data;
        }
    }
    
    private final SectionRenderDispatcher factory;
    private final Long2ObjectOpenHashMap<Column> columnMap = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Preset> presets = new Long2ObjectOpenHashMap<>();
    private Preset currentPreset = null;
    
    public final int minSectionY;
    public final int endSectionY;
    
    private final SectionOcclusionGraph occlusionGraph;
    private final int renderDistance;
    private final int gridXZ;
    private final int gridY;
    
    // Read by the section occlusion graph thread.
    private volatile RenderSection[] activeSections = null;
    private volatile SectionPos cameraSectionPos =
        SectionPos.of(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
    
    private boolean isAlive = true;
    
    public static void init() {
        ImmPtlClientChunkMap.clientChunkUnloadSignal.connect(section -> {
            ResourceKey<Level> dimension = section.getLevel().dimension();
            
            LevelRenderer worldRenderer = ClientWorldLoader.WORLD_RENDERER_MAP.get(dimension);
            
            if (worldRenderer != null) {
                ViewArea viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                    immPtlViewArea.onChunkUnload(section.getPos().x(), section.getPos().z());
                }
            }
        });
        
        IPGlobal.POST_CLIENT_TICK_EVENT.register(() -> {
            if (ClientWorldLoader.getIsInitialized()) {
                for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                    LevelRenderer worldRenderer =
                        ClientWorldLoader.getWorldRenderer(world.dimension());
                    ViewArea viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                    if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                        immPtlViewArea.tick();
                    }
                }
            }
        });
    }
    
    public ImmPtlViewArea(
        SectionRenderDispatcher sectionBuilder,
        int minY, int maxY, int minSectionY, int maxSectionY,
        int renderDistance,
        SectionOcclusionGraph occlusionGraph
    ) {
        // Radius 0 stops the vanilla storage from eagerly creating every section.
        super(sectionBuilder, minY, maxY, minSectionY, maxSectionY, 0, occlusionGraph);
        factory = sectionBuilder;
        this.occlusionGraph = occlusionGraph;
        this.renderDistance = renderDistance;
        this.gridXZ = renderDistance * 2 + 1;
        this.gridY = maxSectionY - minSectionY + 1;
        this.minSectionY = minSectionY;
        this.endSectionY = maxSectionY + 1;
    }
    
    @Override
    public void releaseAllBuffers() {
        getAllActiveBuiltChunks().forEach(RenderSection::reset);
        columnMap.clear();
        presets.clear();
        activeSections = null;
        isAlive = false;
    }
    
    @Override
    public int size() {
        return gridXZ * gridXZ * gridY;
    }
    
    @Override
    public int getViewDistance() {
        return renderDistance;
    }
    
    @Override
    public SectionPos getCameraSectionPos() {
        return cameraSectionPos;
    }
    
    /**
     * Called only during vanilla outer world rendering, never during portal rendering.
     * The section occlusion graph reads the sections from another thread.
     */
    @Override
    public boolean repositionCamera(SectionPos newSectionPos) {
        if (newSectionPos.equals(cameraSectionPos)) {
            return false;
        }
        
        Profiler.get().push("built_section_storage");
        
        int cameraChunkX = newSectionPos.x();
        int cameraChunkZ = newSectionPos.z();
        
        Preset preset = presets.computeIfAbsent(
            ChunkPos.pack(cameraChunkX, cameraChunkZ),
            whatever -> createPresetByChunkPos(cameraChunkX, cameraChunkZ)
        );
        preset.lastActiveTime = System.nanoTime();
        
        this.activeSections = preset.data;
        this.currentPreset = preset;
        this.cameraSectionPos = newSectionPos;
        Profiler.get().pop();
        
        occlusionGraph.invalidate();
        return true;
    }
    
    public RenderSection provideBuiltChunkByChunkPos(int cx, int cy, int cz) {
        Column column = provideColumn(ChunkPos.pack(cx, cz));
        int offsetChunkY = Math.clamp(
            cy - minSectionY, 0, gridY - 1
        );
        return column.sections[offsetChunkY];
    }
    
    /**
     * {@link ViewArea#repositionCamera}
     */
    private Preset createPresetByChunkPos(int sectionX, int sectionZ) {
        RenderSection[] sections1 =
            new RenderSection[this.gridXZ * this.gridY * this.gridXZ];
        
        for (int cx = 0; cx < this.gridXZ; ++cx) {
            int xBlockSize = this.gridXZ * 16;
            int xStart = (sectionX << 4) - xBlockSize / 2;
            int px = xStart + Math.floorMod(cx * 16 - xStart, xBlockSize);
            
            for (int cz = 0; cz < this.gridXZ; ++cz) {
                int zBlockSize = this.gridXZ * 16;
                int zStart = (sectionZ << 4) - zBlockSize / 2;
                int pz = zStart + Math.floorMod(cz * 16 - zStart, zBlockSize);
                
                Validate.isTrue(px % 16 == 0);
                Validate.isTrue(pz % 16 == 0);
                
                Column column = provideColumn(ChunkPos.pack(px >> 4, pz >> 4));
                
                for (int offsetCy = 0; offsetCy < this.gridY; ++offsetCy) {
                    int index = this.getChunkIndex(cx, offsetCy, cz);
                    sections1[index] = column.sections[offsetCy];
                }
            }
        }
        
        return new Preset(sections1);
    }
    
    /**
     * {@link ViewArea#repositionCamera}
     */
    private void foreachPresetCoveredChunkPoses(
        int centerChunkX, int centerChunkZ,
        LongConsumer func
    ) {
        RenderSection[] sections1 =
            new RenderSection[this.gridXZ * this.gridY * this.gridXZ];
        
        for (int cx = 0; cx < this.gridXZ; ++cx) {
            int xBlockSize = this.gridXZ * 16;
            int xStart = (centerChunkX << 4) - xBlockSize / 2;
            int px = xStart + Math.floorMod(cx * 16 - xStart, xBlockSize);
            
            for (int cz = 0; cz < this.gridXZ; ++cz) {
                int zBlockSize = this.gridXZ * 16;
                int zStart = (centerChunkZ << 4) - zBlockSize / 2;
                int pz = zStart + Math.floorMod(cz * 16 - zStart, zBlockSize);
                
                Validate.isTrue(px % 16 == 0);
                Validate.isTrue(pz % 16 == 0);
                
                long sectionPos = ChunkPos.pack(px >> 4, pz >> 4);
                
                func.accept(sectionPos);
            }
        }
    }
    
    //copy because private
    private int getChunkIndex(int x, int y, int z) {
        return (z * this.gridY + y) * this.gridXZ + x;
    }
    
    public Column provideColumn(long sectionPos) {
        return columnMap.computeIfAbsent(sectionPos, this::createColumn);
    }
    
    private Column createColumn(long sectionPos) {
        RenderSection[] array = new RenderSection[gridY];
        
        int sectionX = ChunkPos.getX(sectionPos);
        int sectionZ = ChunkPos.getZ(sectionPos);
        
        int gridX = Mth.positiveModulo(sectionX, gridXZ);
        int gridZ = Mth.positiveModulo(sectionZ, gridXZ);
        
        for (int offsetCY = 0; offsetCY < gridY; offsetCY++) {
            int sectionY = minSectionY + offsetCY;
            int chunkIndex = getChunkIndex(gridX, offsetCY, gridZ);
            long sectionNode = SectionPos.asLong(sectionX, sectionY, sectionZ);
            array[offsetCY] = factory.new RenderSection(chunkIndex, sectionNode);
        }
        
        return new Column(array);
    }
    
    private void tick() {
        if (!isAlive) {
            return;
        }
        
        ClientLevel worldClient = Minecraft.getInstance().level;
        if (worldClient != null) {
            if (GcMonitor.isMemoryNotEnough()) {
                if (worldClient.getGameTime() % 3 == 0) {
                    purge();
                }
            }
            else {
                if (worldClient.getGameTime() % 213 == 66) {
                    purge();
                }
            }
        }
    }
    
    private void purge() {
        Profiler.get().push("my_built_section_storage_purge");
        
        long dropTime = Helper.secondToNano(GcMonitor.isMemoryNotEnough() ? 3 : 20);
        
        long currentTime = System.nanoTime();
        
        presets.long2ObjectEntrySet().removeIf(entry -> {
            Preset preset = entry.getValue();
            
            long centerChunkPos = entry.getLongKey();
            
            boolean shouldDropPreset = shouldDropPreset(dropTime, currentTime, preset);
            
            if (!shouldDropPreset) {
                foreachPresetCoveredChunkPoses(
                    ChunkPos.getX(centerChunkPos),
                    ChunkPos.getZ(centerChunkPos),
                    columnChunkPos -> {
                        Column column = columnMap.get(columnChunkPos);
                        column.mark = currentTime;
                    }
                );
            }
            
            return shouldDropPreset;
        });
        
        long timeThreshold = Helper.secondToNano(5);
        
        ArrayDeque<RenderSection> toDelete = new ArrayDeque<>();
        
        columnMap.long2ObjectEntrySet().removeIf(entry -> {
            Column column = entry.getValue();
            
            boolean shouldRemove = currentTime - column.mark > timeThreshold;
            if (shouldRemove) {
                toDelete.addAll(Arrays.asList(column.sections));
            }
            
            return shouldRemove;
        });
        
        if (!toDelete.isEmpty()) {
            IPGlobal.PRE_GAME_RENDER_TASK_LIST.addTask(() -> {
                if (toDelete.isEmpty()) {
                    return true;
                }
                
                int num = 0;
                while (!toDelete.isEmpty() && num < 100) {
                    RenderSection builtChunk = toDelete.poll();
                    builtChunk.reset();
                    num++;
                }
                
                return false;
            });
        }
        Profiler.get().pop();
        
    }
    
    private boolean shouldDropPreset(long dropTime, long currentTime, Preset preset) {
        if (preset.data == this.activeSections) {
            return false;
        }
        return currentTime - preset.lastActiveTime > dropTime;
    }
    
    private Set<RenderSection> getAllActiveBuiltChunks() {
        HashSet<RenderSection> result = new HashSet<>();
        
        presets.forEach((key, preset) -> {
            result.addAll(Arrays.asList(preset.data));
        });
        
        RenderSection[] active = activeSections;
        if (active != null) {
            result.addAll(Arrays.asList(active));
        }
        
        // if the active sections are all null, it will have a null
        result.remove(null);
        
        return result;
    }
    
    public int getManagedSectionNum() {
        return columnMap.size() * gridY;
    }
    
    public String getDebugString() {
        return String.format(
            "Built Section Storage Columns:%s",
            columnMap.size()
        );
    }
    
    public int getRadius() {
        return renderDistance;
    }
    
    public boolean isRegionActive(int cxStart, int czStart, int cxEnd, int czEnd) {
        for (int cx = cxStart; cx <= cxEnd; cx++) {
            for (int cz = czStart; cz <= czEnd; cz++) {
                if (columnMap.containsKey(ChunkPos.pack(cx, cz))) {
                    return true;
                }
            }
        }
        
        return false;
    }
    
    public void onChunkUnload(int sectionX, int sectionZ) {
        long sectionPos = ChunkPos.pack(sectionX, sectionZ);
        Column column = columnMap.get(sectionPos);
        if (column != null) {
            for (RenderSection builtChunk : column.sections) {
                ((IERenderSection) builtChunk).portal_fullyReset();
            }
        }
    }
    
    public RenderSection getSectionFromRawArray(
        BlockPos sectionOrigin, RenderSection[] sections
    ) {
        int i = Mth.floorDiv(sectionOrigin.getX(), 16);
        int j = Mth.floorDiv(sectionOrigin.getY(), 16) - minSectionY;
        int k = Mth.floorDiv(sectionOrigin.getZ(), 16);
        if (j >= 0 && j < this.gridY) {
            i = Mth.positiveModulo(i, this.gridXZ);
            k = Mth.positiveModulo(k, this.gridXZ);
            return sections[this.getChunkIndex(i, j, k)];
        }
        else {
            return null;
        }
    }
    
    @Nullable
    @Override
    public RenderSection getRenderSectionAt(BlockPos pos) {
        return getActiveSection(
            SectionPos.blockToSectionCoord(pos.getX()),
            SectionPos.blockToSectionCoord(pos.getY()),
            SectionPos.blockToSectionCoord(pos.getZ())
        );
    }
    
    @Nullable
    @Override
    protected RenderSection getRenderSection(long sectionNode) {
        int sectionX = SectionPos.x(sectionNode);
        int sectionY = SectionPos.y(sectionNode);
        int sectionZ = SectionPos.z(sectionNode);
        
        RenderSection section = getActiveSection(sectionX, sectionY, sectionZ);
        if (section == null && Minecraft.getInstance().isSameThread()) {
            // A portal view does not reposition the view area, so its sections can be outside of the active preset.
            // The column map is only safe to read on the main thread.
            return rawGet(sectionX, sectionY, sectionZ);
        }
        return section;
    }
    
    // It may be accessed from another thread.
    @Nullable
    private RenderSection getActiveSection(int sectionX, int sectionY, int sectionZ) {
        RenderSection[] active = this.activeSections;
        SectionPos center = this.cameraSectionPos;
        if (active == null) {
            return null;
        }
        
        int j = sectionY - minSectionY;
        if (j < 0 || j >= gridY
            || Math.abs(sectionX - center.x()) > renderDistance
            || Math.abs(sectionZ - center.z()) > renderDistance
        ) {
            return null;
        }
        
        int x = Mth.positiveModulo(sectionX, gridXZ);
        int z = Mth.positiveModulo(sectionZ, gridXZ);
        int sectionIndex = this.getChunkIndex(x, j, z);
        RenderSection result = active[sectionIndex];
        
        if (result == null) {
            Helper.err("Null RenderSection " + sectionX + " " + sectionY + " " + sectionZ);
            return null;
        }
        
        ((IERenderSection) result).portal_setIndex(sectionIndex);
        return result;
    }
    
    @Nullable
    public RenderSection rawFetch(int cx, int cy, int cz, long timeMark) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }
        
        long l = ChunkPos.pack(cx, cz);
        Column column = provideColumn(l);
        
        column.mark = timeMark;
        
        int yOffset = cy - minSectionY;
        
        return column.sections[yOffset];
    }
    
    @Nullable
    public RenderSection rawGet(int cx, int cy, int cz) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }
        
        long l = ChunkPos.pack(cx, cz);
        Column column = columnMap.get(l);
        
        if (column == null) {
            return null;
        }
        
        int yOffset = cy - minSectionY;
        
        return column.sections[yOffset];
    }
}
