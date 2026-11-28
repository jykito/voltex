package com.jykito.industrialcore.module;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A list of stacks by slot: the modules installed in a suit piece or a drill (component MODULES), and the cells of a
 * filter module's list (component MODULE_FILTER). Immutable; the stacks inside are never handed out, only copies.
 * Equality compares the stacks by item and components, so a stack holding the same modules counts as unchanged.
 */
public record ModuleList(List<Entry> entries) {

    public static final ModuleList EMPTY = new ModuleList(List.of());

    public record Entry(int slot, ItemStack item) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("slot").forGetter(Entry::slot),
                ItemStack.CODEC.fieldOf("item").forGetter(Entry::item)).apply(i, Entry::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Entry::slot, ItemStack.STREAM_CODEC, Entry::item, Entry::new);

        @Override
        public boolean equals(Object o) {
            return o instanceof Entry e && e.slot == slot && ItemStack.matches(e.item, item);
        }

        @Override
        public int hashCode() { return slot * 31 + ItemStack.hashItemAndComponents(item); }
    }

    public static final Codec<ModuleList> CODEC = Entry.CODEC.listOf().xmap(ModuleList::new, ModuleList::entries);
    public static final StreamCodec<RegistryFriendlyByteBuf, ModuleList> STREAM_CODEC =
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()).map(ModuleList::new, ModuleList::entries);
}
