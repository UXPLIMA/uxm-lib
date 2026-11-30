package com.uxplima.uxmessentials.api.query;

import java.util.List;
import java.util.UUID;

import com.uxplima.uxmessentials.api.view.UxmLocation;
import com.uxplima.uxmessentials.api.view.UxmRegion;

/** uxmEssentials' guard checks in their published shape, for tests only. */
public interface UxmGuardQuery {

    boolean allowed(UUID player, String action, UxmLocation where);

    List<UxmRegion> within(UxmLocation where, int radius);
}
