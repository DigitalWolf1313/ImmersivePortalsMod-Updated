package qouteall.imm_ptl.peripheral.dim_stack;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;
import qouteall.q_misc_util.Helper;

import java.util.ArrayList;
import java.util.List;

public class DimListWidget extends AbstractSelectionList<DimEntryWidget> {
    
    public static final int ROW_WIDTH = 300;
    
    public static interface DraggingCallback {
        void run(int selectedIndex, int mouseOnIndex);
    }
    
    public final Screen parent;
    private final Type type;
    @Nullable
    private final DraggingCallback draggingCallback;
    
    
    public static enum Type {
        mainDimensionList, addDimensionList
    }
    
    public DimListWidget(
        int width,
        int height,
        int top,
        int itemHeight,
        Screen parent,
        Type type,
        @Nullable DraggingCallback draggingCallback
    ) {
        super(Minecraft.getInstance(), width, height, top, itemHeight);
        this.parent = parent;
        this.type = type;
        this.draggingCallback = draggingCallback;
    }
    
    /**
     * Inserts the widget at the index.
     * The selection and scroll position are kept.
     */
    public void ip_insert(int index, DimEntryWidget widget) {
        List<DimEntryWidget> newEntries = new ArrayList<>(children());
        newEntries.add(index, widget);
        ip_rebuild(newEntries);
    }
    
    /**
     * Removes the widget at the index.
     * The selection is cleared if the removed widget was selected.
     */
    public void ip_removeAt(int index) {
        List<DimEntryWidget> newEntries = new ArrayList<>(children());
        newEntries.remove(index);
        ip_rebuild(newEntries);
    }
    
    /**
     * Replaces the widget at the index.
     * The selection is cleared if the replaced widget was selected.
     */
    public void ip_replaceAt(int index, DimEntryWidget widget) {
        List<DimEntryWidget> newEntries = new ArrayList<>(children());
        newEntries.set(index, widget);
        ip_rebuild(newEntries);
    }
    
    public void ip_clear() {
        clearEntries();
        setScrollAmount(0);
    }
    
    /**
     * Swaps two widgets.
     * The children list is unmodifiable, so swapping must go through this method.
     */
    public void ip_swap(int firstIndex, int secondIndex) {
        swap(firstIndex, secondIndex);
    }
    
    // Entries can only be added at the end, so the whole list is re-added.
    private void ip_rebuild(List<DimEntryWidget> newEntries) {
        DimEntryWidget oldSelected = getSelected();
        double oldScroll = scrollAmount();
        
        clearEntries();
        for (DimEntryWidget entry : newEntries) {
            addEntry(entry);
        }
        
        if (oldSelected != null && newEntries.contains(oldSelected)) {
            setSelected(oldSelected);
        }
        setScrollAmount(oldScroll);
    }
    
    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (type == Type.mainDimensionList && draggingCallback != null) {
            DimEntryWidget selected = getSelected();
        
            if (selected != null) {
                DimEntryWidget mouseOn = getEntryAtPosition(mouseX, mouseY);
                if (mouseOn != null) {
                    if (mouseOn != selected) {
                        int selectedIndex = children().indexOf(selected);
                        int mouseOnIndex = children().indexOf(mouseOn);
                        if (selectedIndex != -1 && mouseOnIndex != -1) {
                            draggingCallback.run(selectedIndex, mouseOnIndex);
                        }
                        else {
                            Helper.err("Invalid dragging");
                        }
                    }
                }
            }
        }
        
        return super.mouseDragged(event, deltaX, deltaY);
    }
    
    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
    
    }
    
    // make it wider
    @Override
    public int getRowWidth() {
        return ROW_WIDTH;
    }
    
    @Override
    protected int scrollBarX() {
        return (width - ROW_WIDTH) / 2 + ROW_WIDTH;
    }
    
    @Override
    protected void extractListBackground(GuiGraphicsExtractor guiGraphics) {
        // don't render background
    }
}
