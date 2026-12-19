package com.gmnh.desktop.game;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.content.ContentRegistry;

import java.util.ArrayList;
import java.util.List;

/** 9格物品栏 + 27格背包。堆叠上限读取统一内容表。 */
public final class Inventory {
    public static final class Slot {
        public String itemId;
        public int count;
        public Slot(String itemId, int count) { this.itemId = itemId; this.count = count; }
        public Slot copy() { return itemId == null ? null : new Slot(itemId, count); }
    }

    public final int hotbarSize;
    public final int backpackSize;
    private final Slot[] slots;
    private final ContentRegistry content;
    private int selected;

    public Inventory(ContentRegistry content) { this(content, 9, 27); }
    public Inventory(ContentRegistry content, int hotbarSize, int backpackSize) {
        this.content = content;
        this.hotbarSize = hotbarSize;
        this.backpackSize = backpackSize;
        this.slots = new Slot[hotbarSize + backpackSize];
    }
    public int totalSize() { return slots.length; }
    public boolean inRange(int index) { return index >= 0 && index < slots.length; }
    private int maxStack(String itemId) {
        ContentDefs.ItemDef def = content.getItem(itemId);
        return def == null ? 64 : Math.max(1, def.stackSize());
    }
    public Slot getSlot(int index) { return inRange(index) && slots[index] != null ? slots[index].copy() : null; }
    public Slot selectedSlot() { return getSlot(selected); }
    public int selected() { return selected; }
    public boolean select(int index) {
        if (index < 0 || index >= hotbarSize) return false;
        selected = index; return true;
    }
    public void setSlot(int index, String itemId, int count) {
        if (!inRange(index)) throw new IllegalArgumentException("物品栏槽位非法: " + index);
        if (itemId == null || count <= 0) { slots[index] = null; return; }
        int max = maxStack(itemId);
        if (count > max) throw new IllegalArgumentException("槽位 " + index + " 数量超过堆叠上限 " + max);
        slots[index] = new Slot(itemId, count);
    }
    public List<Slot> hotbar() { return slice(0, hotbarSize); }
    public List<Slot> backpack() { return slice(hotbarSize, slots.length); }
    private List<Slot> slice(int from, int to) {
        List<Slot> out = new ArrayList<>();
        for (int i = from; i < to; i++) out.add(slots[i] == null ? null : slots[i].copy());
        return out;
    }
    public int count(String itemId) {
        int n = 0; for (Slot s : slots) if (s != null && s.itemId.equals(itemId)) n += s.count; return n;
    }
    /** 先补已有堆叠，再找空槽（物品栏优先）；返回未放下的剩余数量。 */
    public int add(String itemId, int count) {
        int remaining = Math.max(0, count);
        int max = maxStack(itemId);
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            Slot s = slots[i];
            if (s != null && s.itemId.equals(itemId) && s.count < max) {
                int n = Math.min(max - s.count, remaining); s.count += n; remaining -= n;
            }
        }
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            if (slots[i] == null) {
                int n = Math.min(max, remaining); slots[i] = new Slot(itemId, n); remaining -= n;
            }
        }
        return remaining;
    }
    public boolean remove(String itemId, int count) {
        int remaining = Math.max(0, count);
        if (this.count(itemId) < remaining) return false;
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            Slot s = slots[i];
            if (s != null && s.itemId.equals(itemId)) {
                int n = Math.min(s.count, remaining); s.count -= n; remaining -= n;
                if (s.count == 0) slots[i] = null;
            }
        }
        return true;
    }
    public boolean consumeSelected(int count) {
        Slot s = slots[selected];
        if (s == null || s.count < count) return false;
        s.count -= count;
        if (s.count == 0) slots[selected] = null;
        return true;
    }
    public int findDestination(String itemId, int start, int end) {
        int max = maxStack(itemId);
        for (int i = start; i < end; i++) {
            Slot s = slots[i];
            if (s != null && s.itemId.equals(itemId) && s.count < max) return i;
        }
        for (int i = start; i < end; i++) if (slots[i] == null) return i;
        return -1;
    }
    /** 空目标则移动；同物品合并到上限；不同物品交换。 */
    public boolean moveStack(int from, int to) {
        if (!inRange(from) || !inRange(to) || from == to) return false;
        Slot src = slots[from];
        if (src == null) return false;
        Slot dest = slots[to];
        if (dest == null) { slots[to] = src; slots[from] = null; return true; }
        if (dest.itemId.equals(src.itemId)) {
            int room = Math.max(0, maxStack(src.itemId) - dest.count);
            if (room > 0) {
                int n = Math.min(room, src.count); dest.count += n; src.count -= n;
                if (src.count == 0) slots[from] = null;
            }
            return true;
        }
        slots[to] = src; slots[from] = dest;
        return true;
    }
}
