package dev.portablepocketcabin;

import java.util.UUID;

/** A single input in a vanilla furnace, linked to its order even when the room moves. */
public interface FurnaceWork {
	UUID cabinBatch();
	void cabinBatch(UUID id);
	int cabinProgress();
	int cabinHeat();
	boolean cabinFinished();
}
