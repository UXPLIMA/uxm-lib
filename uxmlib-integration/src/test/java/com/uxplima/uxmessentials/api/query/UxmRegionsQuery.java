package com.uxplima.uxmessentials.api.query;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.uxplima.uxmessentials.api.view.UxmLocation;
import com.uxplima.uxmessentials.api.view.UxmRegion;

/** uxmEssentials' region reads in their published shape, for tests only. */
public interface UxmRegionsQuery {

    boolean available();

    CompletableFuture<List<UxmRegion>> at(UxmLocation where);
}
