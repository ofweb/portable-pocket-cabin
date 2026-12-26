package dev.portablepocketcabin;

import java.util.UUID;

public interface BrewingWork {
	int cabinFuel();
	int cabinTime();
	UUID cabinBatch();
	void cabinBatch(UUID id);
}
