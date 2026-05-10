package simu.model;

import simu.framework.IEventType;

public enum EventType implements IEventType {
    // Bank arrival
    ARRIVAL,

    // Pre-teller processing (e.g. reception / document check)
    PRECHECK1_END,
    PRECHECK2_END,

    // Teller service end events (one per teller)
    TELLER0_END,
    TELLER1_END,
    TELLER2_END,
    TELLER3_END,

    // Post-teller processing points
    AFTERCARE1_END,
    AFTERCARE2_END,

    // Optional specialist service after teller
    CONSULTATION_END
}
