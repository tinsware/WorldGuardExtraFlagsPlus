package dev.tins.worldguardextraflagsplus.listeners;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.bukkit.event.block.UseBlockEvent;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.session.SessionManager;
import dev.tins.worldguardextraflagsplus.Config;
import dev.tins.worldguardextraflagsplus.Messages;
import dev.tins.worldguardextraflagsplus.flags.Flags;
import dev.tins.worldguardextraflagsplus.flags.helpers.InteractGroup;
import dev.tins.worldguardextraflagsplus.wg.WorldGuardUtils;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.Set;

/**
 * Handles the {@code allow-block-interact} and {@code deny-block-interact} flags.
 */
@RequiredArgsConstructor
public class BlockInteractListener implements Listener
{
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

		ApplicableRegionSet regions = this.regionContainer.createQuery()
				.getApplicableRegions(BukkitAdapter.adapt(block.getLocation()));
		boolean allowed = matchesAny(regions.queryValue(localPlayer, Flags.ALLOW_BLOCK_INTERACT), block.getType());
		boolean denied = matchesAny(regions.queryValue(localPlayer, Flags.DENY_BLOCK_INTERACT), block.getType());

		if (denied && (!allowed || Config.isDenyFirst()))
		{
			event.setResult(Event.Result.DENY);
			Messages.sendMessageWithCooldown(player, "block-interact-denied");
		}
		else if (allowed)
		{
			event.setResult(Event.Result.ALLOW);
		}
	}

	private static boolean matchesAny(Set<InteractGroup> groups, Material material)
	{
		return groups != null && groups.stream().anyMatch(group -> group.matches(material));
	}
}
