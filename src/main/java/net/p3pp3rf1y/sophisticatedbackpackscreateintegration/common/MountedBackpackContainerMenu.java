package net.p3pp3rf1y.sophisticatedbackpackscreateintegration.common;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackSettingsHandler;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.IBackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.LinkedStorageBackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.client.gui.BackpackTranslationHelper;
import net.p3pp3rf1y.sophisticatedbackpacks.network.BackpackSettingsPayload;
import net.p3pp3rf1y.sophisticatedbackpackscreateintegration.backpack.MountedBackpackClientInfoPayload;
import net.p3pp3rf1y.sophisticatedbackpackscreateintegration.init.ModContent;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.ISyncedContainer;
import net.p3pp3rf1y.sophisticatedcore.compat.create.MountedStorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.compat.create.MountedStorageSettingsContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.ContainerContents;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.ClientLinkedStorageContents;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.ILinkedStorageContents;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageEndpointData;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageSettingsPayload;
import net.p3pp3rf1y.sophisticatedcore.renderdata.RenderData;
import net.p3pp3rf1y.sophisticatedcore.settings.itemdisplay.ItemDisplaySettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.util.NoopStorageWrapper;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public class MountedBackpackContainerMenu extends MountedStorageContainerMenuBase implements ISyncedContainer {
	private final MountedBackpackContext context;
	private ContainerContents.SettingsData lastLinkedSettingsData = null;

	public MountedBackpackContainerMenu(int containerId, Player player, MountedBackpackContext context) {
		this(ModContent.MOUNTED_BACKPACK_CONTAINER_TYPE.get(), containerId, player, context);
	}

	public MountedBackpackContainerMenu(MenuType<?> menuType, int containerId, Player player, MountedBackpackContext context) {
		this(menuType, containerId, player, context, context.getBackpackWrapper(player));
	}

	public MountedBackpackContainerMenu(int containerId, Player player, MountedBackpackContext context, IBackpackWrapper wrapper) {
		this(ModContent.MOUNTED_BACKPACK_CONTAINER_TYPE.get(), containerId, player, context, wrapper);
	}

	private MountedBackpackContainerMenu(MenuType<?> menuType, int containerId, Player player, MountedBackpackContext context, IStorageWrapper wrapper) {
		super(menuType, containerId, player, wrapper, context.getParentBackpackWrapper(player).orElse(NoopStorageWrapper.INSTANCE), -1, false,
				context.getContraptionEntityId(), context.getLocalPos());
		this.context = context;
	}

	public static MountedBackpackContainerMenu fromBuffer(int windowId, Inventory playerInventory, FriendlyByteBuf buffer) {
		return new MountedBackpackContainerMenu(windowId, playerInventory.player, MountedBackpackContext.fromBuffer(buffer, playerInventory.player));
	}

	@Override
	protected void onUpgradeChanged() {
		if (player.level().isClientSide()) {
			return;
		}
		storageWrapper.getSettingsHandler().getTypeCategory(ItemDisplaySettingsCategory.class).itemsChanged();
		context.setBlockRenderDirty(player);
		if (player instanceof ServerPlayer serverPlayer && storageWrapper instanceof IBackpackWrapper backpackWrapper
				&& !(backpackWrapper instanceof LinkedStorageBackpackWrapper)) {
			PacketDistributor.sendToPlayer(serverPlayer, new MountedBackpackClientInfoPayload(context.getContraptionEntityId(), context.getLocalPos(),
					backpackWrapper.getRenderDataHandler().getData().copy(), backpackWrapper.getColumnsTaken()));
		}
	}

	@Override
	protected void sendStorageSettingsToClient() {
		if (player.level().isClientSide()) {
			return;
		}
		Optional<UUID> groupId = getLinkedStorageGroupId();
		if (player instanceof ServerPlayer serverPlayer && groupId.isPresent()) {
			ContainerContents.SettingsData settingsData = storageWrapper.getSettingsHandler().getSettingsData();
			if (lastLinkedSettingsData == null || !lastLinkedSettingsData.equals(settingsData)) {
				lastLinkedSettingsData = settingsData.copy();
				PacketDistributor.sendToPlayer(serverPlayer, new LinkedStorageSettingsPayload(groupId.get(), lastLinkedSettingsData));
			}
			return;
		}
		super.sendStorageSettingsToClient();
	}

	@Override
	public boolean detectSettingsChangeAndReload() {
		Optional<UUID> groupId = getLinkedStorageGroupId();
		if (groupId.isPresent()) {
			if (player.level().isClientSide()) {
				UUID linkedGroupId = groupId.get();
				boolean snapshotChanged = ClientLinkedStorageContents.removeUpdatedGroup(linkedGroupId);
				boolean settingsChanged = ClientLinkedStorageContents.removeUpdatedSettings(linkedGroupId);
				if (snapshotChanged || settingsChanged) {
					ILinkedStorageContents contents = ClientLinkedStorageContents.getContents(linkedGroupId)
							.orElseThrow(() -> new IllegalStateException("Updated linked backpack group has no snapshot: " + linkedGroupId));
					storageWrapper.getSettingsHandler().reloadFrom(contents.contents().settings());
					return true;
				}
			}
			return false;
		}
		return super.detectSettingsChangeAndReload();
	}

	@Override
	@Nullable
	protected MountedStorageSettingsContainerMenuBase instantiateSettingsContainerMenu(int windowId, Player player, int contraptionEntityId,
			BlockPos localPos) {
		if (!(player instanceof ServerPlayer serverPlayer)) {
			return null;
		}
		IBackpackWrapper wrapper = context.resolveMenuWrapper(serverPlayer).orElse(null);
		if (wrapper == null) {
			return null;
		}
		MountedBackpackSettingsContainerMenu menu = new MountedBackpackSettingsContainerMenu(windowId, player, context, wrapper);
		if (!menu.stillValid(player)) {
			context.close();
			return null;
		}
		return menu;
	}

	@Override
	protected void writeSettingsContainerMenuExtraData(FriendlyByteBuf buffer) {
		if (player instanceof ServerPlayer serverPlayer) {
			context.toBuffer(buffer, serverPlayer);
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return super.stillValid(player) && (player.level().isClientSide() || context.isMenuValid(player, storageWrapper));
	}

	@Override
	protected CustomPacketPayload instantiateSettingsPayload(UUID uuid, ContainerContents.SettingsData settingsData) {
		return new BackpackSettingsPayload(uuid, settingsData);
	}

	@Override
	protected CompoundTag getSettingsTag(CompoundTag contents) {
		return contents.getCompoundOrEmpty(BackpackSettingsHandler.SETTINGS_TAG);
	}

	@Override
	protected String getSettingsTitleKey() {
		return BackpackTranslationHelper.INSTANCE.translGui("settings.title");
	}

	public MountedBackpackContext getContext() {
		return context;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		context.close();
	}

	public void syncClientInfo(RenderData renderData, int previousPhysicalColumnsTaken, int columnsTaken) {
		boolean columnsChanged = previousPhysicalColumnsTaken != columnsTaken;
		storageWrapper.getRenderDataHandler().reloadFrom(renderData);
		storageWrapper.setColumnsTaken(columnsTaken, false);
		if (columnsChanged) {
			storageWrapper.onContentsUpdated();
			refreshAllSlots();
			onUpgradesChanged();
		}
	}

	public void syncClientProfile(RenderData renderData, int columnsTaken) {
		syncClientInfo(renderData, storageWrapper.getColumnsTaken(), columnsTaken);
	}

	@Override
	public Optional<UUID> getLinkedStorageGroupId() {
		if (!(storageWrapper instanceof IBackpackWrapper backpackWrapper)) {
			return Optional.empty();
		}
		return Optional.ofNullable(backpackWrapper.getBackpack().get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT)).map(LinkedStorageEndpointData::groupId);
	}
}
