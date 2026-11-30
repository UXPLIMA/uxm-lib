package com.uxplima.uxmessentials.api.view;

import java.util.List;

/** uxmEssentials' region view in its published shape, for tests only. */
public record UxmRegion(String world, String id, int priority, List<String> owners, List<String> members) {}
