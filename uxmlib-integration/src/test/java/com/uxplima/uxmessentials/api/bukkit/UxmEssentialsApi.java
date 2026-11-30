package com.uxplima.uxmessentials.api.bukkit;

import java.util.Optional;

import com.uxplima.uxmessentials.api.query.UxmGuardQuery;
import com.uxplima.uxmessentials.api.query.UxmRegionsQuery;

/** The part of uxmEssentials' published API the guard binding calls, in its published shape, for tests only. */
public interface UxmEssentialsApi {

    Optional<UxmGuardQuery> guard();

    Optional<UxmRegionsQuery> regions();
}
