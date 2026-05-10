package simu.framework;

/** Controller uses this interface to control the engine. */
public interface IEngine {
    void setSimulationTime(double time);
    void setDelay(long time);
    long getDelay();
}
