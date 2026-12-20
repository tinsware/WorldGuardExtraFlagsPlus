package dev.tins.worldguardextraflagsplus.listeners;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.bukkit.event.DelegateEvent;
import com.sk89q.worldguard.bukkit.event.block.UseBlockEvent;
import com.sk89q.worldguard.bukkit.event.entity.UseEntityEvent;
import com.sk89q.worldguard.bukkit.internal.WGMetadata;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.session.MoveType;
import com.sk89q.worldguard.session.SessionManager;
import dev.tins.worldguardextraflagsplus.Config;
import dev.tins.worldguardextraflagsplus.Messages;
import dev.tins.worldguardextraflagsplus.flags.Flags;
import dev.tins.worldguardextraflagsplus.flags.helpers.InteractGroup;
import dev.tins.worldguardextraflagsplus.wg.WorldGuardUtils;
import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Handles the {@code allow-block-interact} and {@code deny-block-interact} flags.
 */
@RequiredArgsConstructor
public class BlockInteractListener implements Listener
{
	// RegionProtectionListener.DENY_MESSAGE_KEY, private in WorldGuard
	private static final String WORLDGUARD_DENY_MESSAGE_KEY = "worldguard.region.lastMessage";

	private final WorldGuardPlugin worldGuardPlugin;
	private final RegionContainer regionContainer;
	private final SessionManager sessionManager;

	// LOWEST: the result must be set before WorldGuard's own protection listener (NORMAL) decides
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onUseBlock(UseBlockEvent event)
	{
		// WorldGuard pre-allows clicks that change nothing (left clicks, iron doors)
		if (event.getResult() == Event.Result.ALLOW)
		{
			return;
		}

		// WorldGuard also fires this event for explosions, projectiles and blacklisted items; only handle real clicks
		if (!(event.getOriginalEvent() instanceof PlayerInteractEvent interactEvent))
		{
			return;
		}

		Block block = interactEvent.getClickedBlock();
		if (block == null || !event.getBlocks().contains(block))
		{
			return;
		}

		Player player = interactEvent.getPlayer();
		LocalPlayer localPlayer = this.worldGuardPlugin.wrapPlayer(player);
		if (WorldGuardUtils.hasBypass(this.sessionManager, localPlayer, player))
		{
			return;
		}

		applyResult(event, player, this.evaluate(localPlayer, block.getLocation(), group -> group.matches(block.getType())));
	}

	// LOWEST: same reason as onUseBlock
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onUseEntity(UseEntityEvent event)
	{
		if (event.getResult() == Event.Result.ALLOW
				|| !(event.getOriginalEvent() instanceof PlayerInteractEntityEvent interactEvent)
				|| !isCushion(event.getEntity()))
		{
			return;
		}

		Player player = interactEvent.getPlayer();
		LocalPlayer localPlayer = this.worldGuardPlugin.wrapPlayer(player);
		if (WorldGuardUtils.hasBypass(this.sessionManager, localPlayer, player))
		{
			return;
		}

		applyResult(event, player, this.evaluateCushion(localPlayer, event.getEntity()));
	}

	// WorldGuard checks mounting separately from the click and would still tell the player "you can't ride that"
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onCushionMountStart(EntityMountEvent event)
	{
		if (event.getEntity() instanceof Player player && this.isAllowedCushion(player, event.getMount()))
		{
			WGMetadata.put(player, WORLDGUARD_DENY_MESSAGE_KEY, System.currentTimeMillis());
		}
	}

	// shortcut: a cancel by another plugin is also undone where WorldGuard denies riding, track cancel sources if that conflicts
	@EventHandler(priority = EventPriority.HIGHEST)
	public void onCushionMount(EntityMountEvent event)
	{
		if (!event.isCancelled() || !(event.getEntity() instanceof Player player) || !this.isAllowedCushion(player, event.getMount()))
		{
			return;
		}

		LocalPlayer localPlayer = this.worldGuardPlugin.wrapPlayer(player);
		com.sk89q.worldedit.util.Location location = BukkitAdapter.adapt(event.getMount().getLocation());

		// Only undo WorldGuard's ride/interact denial; entry restrictions must still apply
		if (!this.regionContainer.createQuery().testBuild(location, localPlayer,
					com.sk89q.worldguard.protection.flags.Flags.RIDE, com.sk89q.worldguard.protection.flags.Flags.INTERACT)
				&& this.sessionManager.get(localPlayer).testMoveTo(localPlayer, location, MoveType.EMBARK, true) == null)
		{
			event.setCancelled(false);
		}
	}

	private boolean isAllowedCushion(Player player, Entity entity)
	{
		return isCushion(entity)
				&& this.evaluateCushion(this.worldGuardPlugin.wrapPlayer(player), entity) == Event.Result.ALLOW;
	}

	private Event.Result evaluateCushion(LocalPlayer localPlayer, Entity cushion)
	{
		return this.evaluate(localPlayer, cushion.getLocation(), group -> group == InteractGroup.CUSHIONS);
	}

	private Event.Result evaluate(LocalPlayer localPlayer, Location location, Predicate<InteractGroup> matcher)
	{
		ApplicableRegionSet regions = this.regionContainer.createQuery().getApplicableRegions(BukkitAdapter.adapt(location));
		boolean allowed = matchesAny(regions.queryValue(localPlayer, Flags.ALLOW_BLOCK_INTERACT), matcher);
		boolean denied = matchesAny(regions.queryValue(localPlayer, Flags.DENY_BLOCK_INTERACT), matcher);

		if (denied && (!allowed || Config.isDenyFirst()))
		{
			return Event.Result.DENY;
		}
		return allowed ? Event.Result.ALLOW : Event.Result.DEFAULT;
	}

	private static void applyResult(DelegateEvent event, Player player, Event.Result result)
	{
		if (result == Event.Result.DEFAULT)
		{
			return;
		}

		event.setResult(result);
		if (result == Event.Result.DENY)
		{
			Messages.sendMessageWithCooldown(player, "block-interact-denied");
		}
	}

	// By name: EntityType.CUSHION does not exist on the older servers this plugin supports
	private static boolean isCushion(Entity entity)
	{
		return entity.getType().name().equals("CUSHION");
	}

	private static boolean matchesAny(Set<InteractGroup> groups, Predicate<InteractGroup> matcher)
	{
		return groups != null && groups.stream().anyMatch(matcher);
	}
}
