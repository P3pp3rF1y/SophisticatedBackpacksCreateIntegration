package net.p3pp3rf1y.sophisticatedbackpackscreateintegration.backpack;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.p3pp3rf1y.sophisticatedbackpacks.SophisticatedBackpacks;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.IBackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpackscreateintegration.common.MountedBackpackContainerMenu;
import net.p3pp3rf1y.sophisticatedbackpackscreateintegration.common.MountedBackpackContext;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageInventorySlot;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;

public record MountedSubBackpackOpenPayload(int slotIndex) implements CustomPacketPayload {
	public static final Type<MountedSubBackpackOpenPayload> TYPE = new Type<>(SophisticatedBackpacks.getIdentifier("mounted_subbackpack_open"));

	public static final StreamCodec<ByteBuf, MountedSubBackpackOpenPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.INT,
			MountedSubBackpackOpenPayload::slotIndex, MountedSubBackpackOpenPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handlePayload(MountedSubBackpackOpenPayload payload, IPayloadContext context) {
		if (!(context.player() instanceof ServerPlayer player) || !(player.containerMenu instanceof MountedBackpackContainerMenu menu)
				|| !menu.isFirstLevelStorage() || !menu.stillValid(player) || menu.getContext() instanceof MountedBackpackContext.SubBackpack) {
			return;
		}

		int menuSlot = payload.slotIndex();
		if (menuSlot < 0 || menuSlot >= menu.slots.size() || !(menu.getSlot(menuSlot) instanceof StorageInventorySlot slot)
				|| !(menu.getStorageWrapper() instanceof IBackpackWrapper wrapper)) {
			return;
		}

		InventoryHandler inventory = wrapper.getInventoryHandler();
		int inventorySlot = slot.getSlotIndex();
		if (inventorySlot < 0 || inventorySlot >= inventory.size() || !slot.mayPickup(player)) {
			return;
		}
		ItemStack stack = inventory.getStackInSlot(inventorySlot);
		if (stack.getItem() instanceof BackpackItem && stack.getCount() == 1) {
			MountedSophisticatedBackpack.openMenu(player, menu.getContext().getSubBackpackContext(inventorySlot));
		}
	}
}
