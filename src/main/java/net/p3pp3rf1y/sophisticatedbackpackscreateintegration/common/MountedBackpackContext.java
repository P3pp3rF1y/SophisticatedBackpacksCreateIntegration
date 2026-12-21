package net.p3pp3rf1y.sophisticatedbackpackscreateintegration.common;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackLinkedStorageResolver;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.IBackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.LinkedStorageBackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContext;
import net.p3pp3rf1y.sophisticatedbackpackscreateintegration.backpack.MountedSophisticatedBackpack;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.compat.create.ContraptionHelper;
import net.p3pp3rf1y.sophisticatedcore.compat.create.MountedStorageBase;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.linkedstorage.LinkedStorageEndpointData;
import net.p3pp3rf1y.sophisticatedcore.util.NoopStorageWrapper;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

public class MountedBackpackContext {
	private final int contraptionEntityId;
	private final BlockPos localPos;
	// Server-side identity outlives the menu's disposable nested wrapper.
	@Nullable
	private MountedTarget menuTarget;

	public MountedBackpackContext(int contraptionEntityId, BlockPos localPos) {
		this.contraptionEntityId = contraptionEntityId;
		this.localPos = localPos;
	}

	public Optional<IStorageWrapper> getParentBackpackWrapper(Player player) {
		return Optional.empty();
	}

	public IStorageWrapper getBackpackWrapper(Player player) {
		if (!(player.level().getEntity(contraptionEntityId) instanceof AbstractContraptionEntity contraptionEntity)) {
			return NoopStorageWrapper.INSTANCE;
		}
		MountedStorageBase itemStorage = ContraptionHelper.getMountedStorage(contraptionEntity, localPos);
		if (itemStorage == null) {
			return NoopStorageWrapper.INSTANCE;
		}
		if (itemStorage instanceof MountedSophisticatedBackpack mountedBackpack) {
			mountedBackpack.setLevel(player.level());
			return mountedBackpack.getStorageWrapperForMenu();
		}

		return itemStorage.getStorageWrapper();
	}

	public MountedBackpackContext getSubBackpackContext(int subBackpackSlotIndex) {
		return withMenuTarget(new SubBackpack(contraptionEntityId, localPos, subBackpackSlotIndex));
	}

	public MountedBackpackContext getParentBackpackContext() {
		return this;
	}

	protected MountedBackpackContext withMenuTarget(MountedBackpackContext context) {
		context.menuTarget = menuTarget;
		return context;
	}

	public Optional<IBackpackWrapper> resolveMenuWrapper(ServerPlayer player) {
		MountedTarget target = findMenuTarget(player);
		if (target == null || !matchesMenuTarget(target)) {
			return Optional.empty();
		}
		bindMenuBackpack(target.wrapper());
		if (!matchesMenuBackpack(target.wrapper())) {
			return Optional.empty();
		}
		menuTarget = target;
		IStorageWrapper wrapper = resolveBackpackForMenu(player, target.wrapper());
		return wrapper instanceof IBackpackWrapper backpack && backpack != IBackpackWrapper.Noop.INSTANCE ? Optional.of(backpack) : Optional.empty();
	}

	public boolean isMenuValid(Player player, IStorageWrapper wrapper) {
		return getValidatedMenuWrapper(player) == wrapper;
	}

	public boolean isMenuTargetValid(Player player) {
		return getValidatedMenuTarget(player) != null;
	}

	@Nullable
	private IBackpackWrapper getValidatedMenuWrapper(Player player) {
		MountedTarget target = getValidatedMenuTarget(player);
		return target == null ? null : getCachedMenuWrapper(target.wrapper());
	}

	@Nullable
	private MountedTarget getValidatedMenuTarget(Player player) {
		if (menuTarget == null) {
			return null;
		}
		MountedTarget target = findMenuTarget(player);
		return target != null && matchesMenuTarget(target) && matchesMenuBackpack(target.wrapper()) ? target : null;
	}

	@Nullable
	private MountedTarget findMenuTarget(Player player) {
		if (!(player.level().getEntity(contraptionEntityId) instanceof AbstractContraptionEntity entity) || !entity.isAlive()
				|| !player.isWithinEntityInteractionRange(entity, 4.0F)
				|| !(ContraptionHelper.getMountedStorage(entity, localPos) instanceof MountedSophisticatedBackpack storage)
				|| !(storage.getStorageStack().getItem() instanceof BackpackItem) || storage.getStorageStack().getCount() != 1) {
			return null;
		}
		if (menuTarget != null && (menuTarget.entity() != entity || menuTarget.storage() != storage)) {
			return null;
		}
		storage.setLevel(player.level());
		IStorageWrapper wrapper = menuTarget == null ? storage.getStorageWrapperForMenu() : storage.getStorageWrapper();
		return wrapper instanceof IBackpackWrapper backpack && backpack != IBackpackWrapper.Noop.INSTANCE ? new MountedTarget(entity, storage, backpack) : null;
	}

	private boolean matchesMenuTarget(MountedTarget target) {
		return menuTarget == null
				|| (menuTarget.entity() == target.entity() && menuTarget.storage() == target.storage() && menuTarget.wrapper() == target.wrapper());
	}

	protected void bindMenuBackpack(IBackpackWrapper root) {
		// The root backpack was already captured as part of the mounted target.
	}

	protected boolean matchesMenuBackpack(IBackpackWrapper root) {
		return true;
	}

	protected IStorageWrapper resolveBackpackForMenu(ServerPlayer player, IBackpackWrapper root) {
		return root;
	}

	@Nullable
	protected IBackpackWrapper getCachedMenuWrapper(IBackpackWrapper root) {
		return root;
	}

	private record MountedTarget(AbstractContraptionEntity entity, MountedSophisticatedBackpack storage, IBackpackWrapper wrapper) {
	}

	public int getContraptionEntityId() {
		return contraptionEntityId;
	}

	public BlockPos getLocalPos() {
		return localPos;
	}

	public void toBuffer(FriendlyByteBuf buffer) {
		getType().toBuffer(buffer);
		addToBuffer(buffer);
		buffer.writeBoolean(false);
	}

	public void toBuffer(FriendlyByteBuf buffer, ServerPlayer player) {
		IBackpackWrapper wrapper = getValidatedMenuWrapper(player);
		getType().toBuffer(buffer);
		addToBuffer(buffer);
		if (wrapper != null) {
			BackpackContext.writeLinkedStorageSnapshot(buffer, player, wrapper);
		} else {
			buffer.writeBoolean(false);
		}
	}

	public void addToBuffer(FriendlyByteBuf buffer) {
		buffer.writeInt(contraptionEntityId);
		buffer.writeBlockPos(localPos);
	}

	public static MountedBackpackContext fromBuffer(FriendlyByteBuf buffer, Player player) {
		BackpackContext.ContextType type = BackpackContext.ContextType.fromBuffer(buffer);
		MountedBackpackContext context = type == BackpackContext.ContextType.ITEM_SUB_BACKPACK
				? SubBackpack.fromBuffer(buffer)
				: type == BackpackContext.ContextType.ITEM_BACKPACK ? new MountedBackpackContext(buffer.readInt(), buffer.readBlockPos()) : null;
		if (context == null) {
			throw new IllegalArgumentException();
		}
		BackpackContext.readLinkedStorageSnapshot(buffer, player.registryAccess());
		return context;
	}

	public BackpackContext.ContextType getType() {
		return BackpackContext.ContextType.ITEM_BACKPACK;
	}

	public Component getDisplayName(IBackpackWrapper wrapper) {
		return wrapper.getDisplayName();
	}

	public void setBlockRenderDirty(Player player) {
		if (!(player.level().getEntity(contraptionEntityId) instanceof AbstractContraptionEntity contraptionEntity)) {
			return;
		}
		MountedStorageBase mountedStorage = ContraptionHelper.getMountedStorage(contraptionEntity, localPos);
		if (mountedStorage instanceof MountedSophisticatedBackpack mountedSophisticatedBackpack) {
			mountedSophisticatedBackpack.setBlockRenderDirty();
		}
	}

	public void close() {
		// The main wrapper belongs to the mounted storage and outlives individual menus.
	}

	public static class SubBackpack extends MountedBackpackContext {
		private final int subBackpackSlotIndex;
		@Nullable
		private IStorageWrapper parentWrapper;
		@Nullable
		private IBackpackWrapper backpackWrapper;
		@Nullable
		private ItemStack menuBackpackStack;
		@Nullable
		private LinkedStorageEndpointData menuBackpackEndpoint;

		public SubBackpack(int contraptionEntityId, BlockPos localPos, int subBackpackSlotIndex) {
			super(contraptionEntityId, localPos);
			this.subBackpackSlotIndex = subBackpackSlotIndex;
		}

		@Override
		protected void bindMenuBackpack(IBackpackWrapper root) {
			if (menuBackpackStack == null) {
				ItemStack stack = getAccessibleMenuStack(root);
				if (!stack.isEmpty()) {
					menuBackpackStack = stack;
					menuBackpackEndpoint = stack.get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT);
				}
			}
		}

		@Override
		protected boolean matchesMenuBackpack(IBackpackWrapper root) {
			ItemStack stack = getAccessibleMenuStack(root);
			return stack == menuBackpackStack && Objects.equals(menuBackpackEndpoint, stack.get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT));
		}

		private ItemStack getAccessibleMenuStack(IBackpackWrapper root) {
			InventoryHandler inventory = root.getInventoryHandler();
			if (!isSubBackpackSlotInBounds(inventory) || !inventory.isSlotAccessible(subBackpackSlotIndex)) {
				return ItemStack.EMPTY;
			}
			ItemStack stack = inventory.getStackInSlot(subBackpackSlotIndex);
			return stack.getItem() instanceof BackpackItem && stack.getCount() == 1 ? stack : ItemStack.EMPTY;
		}

		@Override
		@Nullable
		protected IBackpackWrapper getCachedMenuWrapper(IBackpackWrapper root) {
			return parentWrapper == root ? backpackWrapper : null;
		}

		@Override
		protected IStorageWrapper resolveBackpackForMenu(ServerPlayer player, IBackpackWrapper root) {
			parentWrapper = root;
			return getBackpackWrapper(player);
		}

		@Override
		public Optional<IStorageWrapper> getParentBackpackWrapper(Player player) {
			if (parentWrapper == null) {
				parentWrapper = super.getBackpackWrapper(player);
			}
			return Optional.of(parentWrapper);
		}

		@Override
		public IStorageWrapper getBackpackWrapper(Player player) {
			return getParentBackpackWrapper(player).map(parent -> {
				InventoryHandler inventory = parent.getInventoryHandler();
				if (!isSubBackpackSlotInBounds(inventory)) {
					closeBackpackWrapper();
					return IBackpackWrapper.Noop.INSTANCE;
				}
				ItemStack stackInSlot = inventory.getStackInSlot(subBackpackSlotIndex);
				if (!(stackInSlot.getItem() instanceof BackpackItem)) {
					closeBackpackWrapper();
					return IBackpackWrapper.Noop.INSTANCE;
				}

				LinkedStorageEndpointData endpoint = stackInSlot.get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT);
				if (backpackWrapper instanceof LinkedStorageBackpackWrapper linkedStorageBackpackWrapper
						&& linkedStorageBackpackWrapper.hasEndpoint(endpoint)) {
					linkedStorageBackpackWrapper.setBackpackStack(stackInSlot);
				} else if (backpackWrapper == null || backpackWrapper.getBackpack() != stackInSlot || backpackWrapper instanceof LinkedStorageBackpackWrapper) {
					closeBackpackWrapper();
					backpackWrapper = BackpackLinkedStorageResolver.resolveOrCreate(player.level(), stackInSlot);
				} else if (endpoint != null) {
					BackpackLinkedStorageResolver.resolve(player.level(), stackInSlot).ifPresent(linkedStorageBackpackWrapper -> {
						closeBackpackWrapper();
						backpackWrapper = linkedStorageBackpackWrapper;
					});
				}
				if (backpackWrapper instanceof LinkedStorageBackpackWrapper linkedStorageBackpackWrapper) {
					linkedStorageBackpackWrapper.setCanonicalContentsChangedHandler(this::saveBackpackStack);
				}
				return backpackWrapper;
			}).orElse(IBackpackWrapper.Noop.INSTANCE);
		}

		@Override
		public void close() {
			closeBackpackWrapper();
		}

		private void closeBackpackWrapper() {
			if (backpackWrapper instanceof LinkedStorageBackpackWrapper linkedStorageBackpackWrapper) {
				linkedStorageBackpackWrapper.close();
			}
			backpackWrapper = null;
		}

		private void saveBackpackStack() {
			if (parentWrapper == null || backpackWrapper == null) {
				return;
			}
			InventoryHandler inventory = parentWrapper.getInventoryHandler();
			if (isSubBackpackSlotInBounds(inventory) && inventory.isSlotAccessible(subBackpackSlotIndex)
					&& isCurrentSubBackpackStack(inventory.getStackInSlot(subBackpackSlotIndex))) {
				ItemStack updatedStack = backpackWrapper.getBackpack();
				inventory.setStackInSlot(subBackpackSlotIndex, ItemStack.EMPTY);
				inventory.setStackInSlot(subBackpackSlotIndex, updatedStack);
				if (menuBackpackStack != null) {
					menuBackpackStack = updatedStack;
				}
			}
		}

		private boolean isSubBackpackSlotInBounds(InventoryHandler inventory) {
			return subBackpackSlotIndex >= 0 && subBackpackSlotIndex < inventory.size();
		}

		private boolean isCurrentSubBackpackStack(ItemStack currentStack) {
			if (menuBackpackStack != null && (currentStack != menuBackpackStack
					|| !Objects.equals(menuBackpackEndpoint, currentStack.get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT)))) {
				return false;
			}
			if (backpackWrapper instanceof LinkedStorageBackpackWrapper linkedStorageBackpackWrapper) {
				return linkedStorageBackpackWrapper.hasEndpoint(currentStack.get(ModCoreDataComponents.LINKED_STORAGE_ENDPOINT));
			}
			return backpackWrapper.getBackpack() == currentStack;
		}

		@Override
		public void addToBuffer(FriendlyByteBuf buffer) {
			super.addToBuffer(buffer);
			buffer.writeInt(subBackpackSlotIndex);
		}

		public static MountedBackpackContext fromBuffer(FriendlyByteBuf buffer) {
			return new MountedBackpackContext.SubBackpack(buffer.readInt(), buffer.readBlockPos(), buffer.readInt());
		}

		@Override
		public MountedBackpackContext getParentBackpackContext() {
			return withMenuTarget(new MountedBackpackContext(getContraptionEntityId(), getLocalPos()));
		}

		@Override
		public BackpackContext.ContextType getType() {
			return BackpackContext.ContextType.ITEM_SUB_BACKPACK;
		}

		@Override
		public Component getDisplayName(IBackpackWrapper wrapper) {
			return Component.literal(BackpackContext.SUBBACKPACK_DISPLAY_NAME_PREFIX + super.getDisplayName(wrapper).getString());
		}
	}
}
