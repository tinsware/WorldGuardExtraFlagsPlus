package dev.tins.worldguardextraflagsplus.flags.helpers;

import com.sk89q.worldguard.protection.flags.EnumFlag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;

import java.util.Arrays;
import java.util.stream.Collectors;

public class InteractGroupFlag extends EnumFlag<InteractGroup>
{
	public InteractGroupFlag(String name)
	{
		super(name, InteractGroup.class);
	}

	@Override
	public InteractGroup parseInput(FlagContext context) throws InvalidFlagFormat
	{
		try
		{
			return super.parseInput(context);
		}
		catch (InvalidFlagFormat e)
		{
			// WorldGuard's own message shows the enum's class name instead of the valid values
			throw new InvalidFlagFormat("Unknown block group '" + context.getUserInput() + "'. Valid groups: "
					+ Arrays.stream(InteractGroup.values()).map(Enum::name).collect(Collectors.joining(", ")));
		}
	}
}
