package simu.model;

import controller.IControllerMtoV;
import simu.framework.ArrivalProcess;
import simu.framework.BankSchedule;
import simu.framework.Clock;
import simu.framework.Engine;
import simu.framework.Event;
import simu.framework.SimulationDatabase;

import java.util.Random;
import java.util.UUID;

public class MyEngine extends Engine {

    private static final int NUM_PRECHECK_POINTS = 2;
    private static final int NUM_TELLERS = 4;
    private static final int NUM_POST_POINTS = 2;
    private static final double MINUTES_PER_WEEK = SimulationDatabase.MINUTES_PER_WEEK;
    private static final double DIRECT_EXIT_PROBABILITY = 0.30;
    private static final double CONSULTATION_PROBABILITY = 0.35;

    private static final EventType[] PRECHECK_EVENTS = {
            EventType.PRECHECK1_END,
            EventType.PRECHECK2_END
    };

    private static final EventType[] TELLER_EVENTS = {
            EventType.TELLER0_END,
            EventType.TELLER1_END,
            EventType.TELLER2_END,
            EventType.TELLER3_END
    };

    private static final EventType[] POST_EVENTS = {
            EventType.AFTERCARE1_END,
            EventType.AFTERCARE2_END
    };

    private static final String[] SERVICE_POINT_NAMES = {
            "Precheck 1",
            "Precheck 2",
            "Teller 1",
            "Teller 2",
            "Teller 3",
            "Teller 4",
            "Aftercare 1",
                "Aftercare 2",
                "Consultation"
    };

    private ArrivalProcess arrivalProcess;
    private final Stats stats = new Stats();
    private final String simulationId = UUID.randomUUID().toString();

    private double arrivalMean = 2.0;
    private double serviceMean = 5.0;
    private double precheckMean = 1.75;
    private double aftercareMean = 1.4;
    private double consultationMean = 6.75;

    private final ServicePoint[] precheckPoints = new ServicePoint[NUM_PRECHECK_POINTS];
    private final ServicePoint[] postPoints = new ServicePoint[NUM_POST_POINTS];
    private ServicePoint consultationPoint;
    private final Random routeGenerator = new Random();

    private int currentSimulationWeek = 1;
    private double nextWeekBoundary = MINUTES_PER_WEEK;
    private StatsSnapshot lastPersistedSnapshot;
    private int currentWeekMaxQueueLength = 0;
    private double lastChartUpdateTime = 0;
    private double lastDayNightUpdateTime = -1;

    private record StatsSnapshot(
            double simulatedMinute,
            int arrived,
            int served,
            int rejected,
            double totalWaitingTime,
            int[] tellerServed,
            double[] tellerBusyTimes
    ) {
    }

    public MyEngine(IControllerMtoV controller) {
        super(controller);
        servicePoints = new ServicePoint[NUM_TELLERS];
        initialiseServicePoints();
    }

    public void setArrivalMean(double mean) {
        this.arrivalMean = mean;
    }

    public void setServiceMean(double mean) {
        this.serviceMean = mean;
    }

    public void setPrecheckMean(double mean) {
        this.precheckMean = mean;
    }

    public void setAftercareMean(double mean) {
        this.aftercareMean = mean;
    }

    public void setConsultationMean(double mean) {
        this.consultationMean = mean;
    }

    @Override
    protected void initialization() {
        initialiseServicePoints();
        currentSimulationWeek = 1;
        nextWeekBoundary = MINUTES_PER_WEEK;
        currentWeekMaxQueueLength = 0;
        lastPersistedSnapshot = createSnapshot(0);
        lastChartUpdateTime = 0;
        lastDayNightUpdateTime = 0;
        controller.clearLiveChart();
        controller.updateLiveChart(0, stats.arrived, stats.served, stats.rejected);
        controller.updateDayNightStatus(BankSchedule.formatSimTime(0), BankSchedule.isOpen(0));
        arrivalProcess = new ArrivalProcess(arrivalMean, eventList, EventType.ARRIVAL);
        arrivalProcess.generateNext();
        Customer.resetIdCounter();
    }

    private void initialiseServicePoints() {
        for (int i = 0; i < NUM_TELLERS; i++) {
            servicePoints[i] = new ServicePoint(serviceMean, eventList, TELLER_EVENTS[i]);
        }
        for (int i = 0; i < NUM_PRECHECK_POINTS; i++) {
            precheckPoints[i] = new ServicePoint(precheckMean, eventList, PRECHECK_EVENTS[i]);
        }
        for (int i = 0; i < NUM_POST_POINTS; i++) {
            postPoints[i] = new ServicePoint(aftercareMean, eventList, POST_EVENTS[i]);
        }
        consultationPoint = new ServicePoint(consultationMean, eventList, EventType.CONSULTATION_END);
    }

    @Override
    protected void runEvent(Event t) {
        switch ((EventType) t.getType()) {
            case ARRIVAL:
                handleArrival();
                break;
            case PRECHECK1_END:
                finishPrecheck(0);
                break;
            case PRECHECK2_END:
                finishPrecheck(1);
                break;
            case TELLER0_END:
                finishService(0);
                break;
            case TELLER1_END:
                finishService(1);
                break;
            case TELLER2_END:
                finishService(2);
                break;
            case TELLER3_END:
                finishService(3);
                break;
            case AFTERCARE1_END:
                finishPostPoint(0);
                break;
            case AFTERCARE2_END:
                finishPostPoint(1);
                break;
            case CONSULTATION_END:
                finishConsultation();
                break;
        }
    }

    private void handleArrival() {
        double now = Clock.getInstance().getTime();

        // If the bank is closed, discard this arrival and schedule next one at opening time
        if (!BankSchedule.isOpen(now)) {
            double nextOpen = BankSchedule.nextOpeningTime(now);
            arrivalProcess.generateNextFrom(nextOpen);
            return;
        }

        Customer newCustomer = new Customer();
        stats.arrived++;

        arrivalProcess.generateNext();
        controller.visualiseCustomer();

        int precheckIdx = findShortestPrecheckQueue();
        boolean accepted = precheckPoints[precheckIdx].addQueue(newCustomer);
        if (!accepted) {
            stats.onRejection();
            refreshView();
            return;
        }
        if (!precheckPoints[precheckIdx].isReserved()) {
            precheckPoints[precheckIdx].beginService();
        }

        updateQueueMaxima();
        refreshView();
    }

    private void finishPrecheck(int precheckIdx) {
        ServicePoint precheckPoint = precheckPoints[precheckIdx];
        Customer customer = precheckPoint.removeQueue();

        if (precheckPoint.isOnQueue()) {
            precheckPoint.beginService();
        }

        if (customer != null) {
            int tellerIdx = findShortestQueue();
            boolean accepted = servicePoints[tellerIdx].addQueue(customer);
            if (!accepted) {
                stats.onRejection();
            } else if (!servicePoints[tellerIdx].isReserved()) {
                servicePoints[tellerIdx].beginService();
            }
        }

        updateQueueMaxima();
        refreshView();
    }

    private void finishService(int tellerIdx) {
        Customer customer = servicePoints[tellerIdx].removeQueue();

        if (customer != null) {
            routeAfterTeller(customer);
        }

        if (servicePoints[tellerIdx].isOnQueue()) {
            servicePoints[tellerIdx].beginService();
        }

        updateQueueMaxima();
        refreshView();
    }

    private void routeAfterTeller(Customer customer) {
        double routeValue = routeGenerator.nextDouble();
        if (routeValue < DIRECT_EXIT_PROBABILITY) {
            stats.onCustomerServed(customer.getWaitingTime());
            return;
        }

        if (routeValue < DIRECT_EXIT_PROBABILITY + CONSULTATION_PROBABILITY) {
            boolean accepted = consultationPoint.addQueue(customer);
            if (!accepted) {
                stats.onRejection();
            } else if (!consultationPoint.isReserved()) {
                consultationPoint.beginService();
            }
            return;
        }

        boolean accepted = postPoints[0].addQueue(customer);
        if (!accepted) {
            stats.onRejection();
        } else if (!postPoints[0].isReserved()) {
            postPoints[0].beginService();
        }
    }

    private void finishPostPoint(int postIdx) {
        Customer customer = postPoints[postIdx].removeQueue();

        if (postPoints[postIdx].isOnQueue()) {
            postPoints[postIdx].beginService();
        }

        if (customer != null) {
            if (postIdx < NUM_POST_POINTS - 1) {
                boolean accepted = postPoints[postIdx + 1].addQueue(customer);
                if (!accepted) {
                    stats.onRejection();
                } else if (!postPoints[postIdx + 1].isReserved()) {
                    postPoints[postIdx + 1].beginService();
                }
            } else {
                stats.onCustomerServed(customer.getWaitingTime());
            }
        }

        updateQueueMaxima();
        refreshView();
    }

    private void finishConsultation() {
        Customer customer = consultationPoint.removeQueue();

        if (consultationPoint.isOnQueue()) {
            consultationPoint.beginService();
        }

        if (customer != null) {
            stats.onCustomerServed(customer.getWaitingTime());
        }

        updateQueueMaxima();
        refreshView();
    }

    @Override
    protected void afterTimeStep() {
        double currentTime = Clock.getInstance().getTime();
        flushCompletedWeeks(currentTime);
        pushChartUpdatesUpTo(currentTime);
        pushDayNightUpdatesUpTo(currentTime);
    }

    private void pushChartUpdatesUpTo(double currentTime) {
        if (currentTime < lastChartUpdateTime) {
            lastChartUpdateTime = currentTime;
            return;
        }

        while (lastChartUpdateTime + 1.0 <= currentTime) {
            lastChartUpdateTime += 1.0;
            controller.updateLiveChart(lastChartUpdateTime, stats.arrived, stats.served, stats.rejected);
        }

        if (currentTime > lastChartUpdateTime) {
            lastChartUpdateTime = currentTime;
            controller.updateLiveChart(currentTime, stats.arrived, stats.served, stats.rejected);
        }
    }

    private void pushDayNightUpdatesUpTo(double currentTime) {
        if (currentTime < lastDayNightUpdateTime) {
            lastDayNightUpdateTime = currentTime;
            return;
        }

        while (lastDayNightUpdateTime + 5.0 <= currentTime) {
            lastDayNightUpdateTime += 5.0;
            boolean open = BankSchedule.isOpen(lastDayNightUpdateTime);
            String label = BankSchedule.formatSimTime(lastDayNightUpdateTime);
            controller.updateDayNightStatus(label, open);
        }

        if (currentTime > lastDayNightUpdateTime) {
            lastDayNightUpdateTime = currentTime;
            boolean open = BankSchedule.isOpen(currentTime);
            String label = BankSchedule.formatSimTime(currentTime);
            controller.updateDayNightStatus(label, open);
        }
    }

    private void flushCompletedWeeks(double currentSimulatedMinute) {
        while (currentSimulatedMinute >= nextWeekBoundary) {
            persistWeek(createSnapshot(nextWeekBoundary), currentWeekMaxQueueLength);
            currentSimulationWeek++;
            nextWeekBoundary += MINUTES_PER_WEEK;
            currentWeekMaxQueueLength = totalWaitingCount();
        }
    }

    private void persistWeek(StatsSnapshot endSnapshot, int weekMaxQueueLength) {
        if (lastPersistedSnapshot == null) {
            lastPersistedSnapshot = endSnapshot;
            return;
        }

        double weekStartMinute = lastPersistedSnapshot.simulatedMinute();
        double weekEndMinute = endSnapshot.simulatedMinute();
        double weekDuration = weekEndMinute - weekStartMinute;
        if (weekDuration <= 0) {
            return;
        }

        int arrivedDelta = endSnapshot.arrived() - lastPersistedSnapshot.arrived();
        int servedDelta = endSnapshot.served() - lastPersistedSnapshot.served();
        int rejectedDelta = endSnapshot.rejected() - lastPersistedSnapshot.rejected();
        double waitingTimeDelta = endSnapshot.totalWaitingTime() - lastPersistedSnapshot.totalWaitingTime();
        double avgWait = servedDelta == 0 ? 0 : waitingTimeDelta / servedDelta;

        int[] tellerServedDelta = new int[NUM_TELLERS];
        double[] tellerUtilisation = new double[NUM_TELLERS];
        double avgUtilisation = 0;
        for (int i = 0; i < NUM_TELLERS; i++) {
            tellerServedDelta[i] = endSnapshot.tellerServed()[i] - lastPersistedSnapshot.tellerServed()[i];
            double busyDelta = endSnapshot.tellerBusyTimes()[i] - lastPersistedSnapshot.tellerBusyTimes()[i];
            tellerUtilisation[i] = busyDelta / weekDuration;
            avgUtilisation += tellerUtilisation[i];
        }
        avgUtilisation /= NUM_TELLERS;

        controller.persistSimulationStats(
                simulationId,
                currentSimulationWeek,
                weekStartMinute,
                weekEndMinute,
                weekDuration,
                arrivedDelta,
                servedDelta,
                rejectedDelta,
                weekMaxQueueLength,
                avgWait,
                avgUtilisation,
                tellerServedDelta,
                tellerUtilisation
        );

        lastPersistedSnapshot = endSnapshot;
    }

    private StatsSnapshot createSnapshot(double simulatedMinute) {
        int[] tellerServed = new int[NUM_TELLERS];
        double[] tellerBusyTimes = new double[NUM_TELLERS];
        for (int i = 0; i < NUM_TELLERS; i++) {
            tellerServed[i] = servicePoints[i].getCustomersServed();
            tellerBusyTimes[i] = servicePoints[i].getBusyTimeUntil(simulatedMinute);
        }

        return new StatsSnapshot(
                simulatedMinute,
                stats.arrived,
                stats.served,
                stats.rejected,
                stats.totalWaitingTime,
                tellerServed,
                tellerBusyTimes
        );
    }

    private void updateQueueMaxima() {
        int totalQueue = totalWaitingCount();
        if (totalQueue > stats.maxQueueLength) {
            stats.maxQueueLength = totalQueue;
        }
        if (totalQueue > currentWeekMaxQueueLength) {
            currentWeekMaxQueueLength = totalQueue;
        }
    }

    private int findShortestQueue() {
        int best = 0;
        for (int i = 1; i < NUM_TELLERS; i++) {
            if (servicePoints[i].queueLength() < servicePoints[best].queueLength()) {
                best = i;
            }
        }
        return best;
    }

    private int findShortestPrecheckQueue() {
        int best = 0;
        for (int i = 1; i < NUM_PRECHECK_POINTS; i++) {
            if (precheckPoints[i].queueLength() < precheckPoints[best].queueLength()) {
                best = i;
            }
        }
        return best;
    }

    private int totalWaitingCount() {
        int sum = 0;
        for (ServicePoint precheckPoint : precheckPoints) {
            sum += precheckPoint.waitingCount();
        }
        for (ServicePoint servicePoint : servicePoints) {
            sum += servicePoint.waitingCount();
        }
        for (ServicePoint postPoint : postPoints) {
            sum += postPoint.waitingCount();
        }
        sum += consultationPoint.waitingCount();
        return sum;
    }

    private void refreshView() {
        int totalPoints = NUM_PRECHECK_POINTS + NUM_TELLERS + NUM_POST_POINTS + 1;
        int[] queues = new int[totalPoints];
        int[] served = new int[totalPoints];

        int at = 0;
        for (ServicePoint precheckPoint : precheckPoints) {
            queues[at] = precheckPoint.waitingCount();
            served[at] = precheckPoint.getCustomersServed();
            at++;
        }

        for (int i = 0; i < NUM_TELLERS; i++, at++) {
            queues[at] = servicePoints[i].waitingCount();
            served[at] = servicePoints[i].getCustomersServed();
        }

        for (int i = 0; i < NUM_POST_POINTS; i++, at++) {
            queues[at] = postPoints[i].waitingCount();
            served[at] = postPoints[i].getCustomersServed();
        }

        queues[at] = consultationPoint.waitingCount();
        served[at] = consultationPoint.getCustomersServed();

        controller.updateServicePointView(stats.arrived, SERVICE_POINT_NAMES, queues, served);
        controller.updateCustomerCounts(stats.arrived, stats.served);
    }

    @Override
    protected void results() {
        double simTime = Clock.getInstance().getTime();
        persistWeek(createSnapshot(simTime), currentWeekMaxQueueLength);

        double[] utils = new double[NUM_TELLERS];
        int[] servedByTeller = new int[NUM_TELLERS];
        for (int i = 0; i < NUM_TELLERS; i++) {
            utils[i] = servicePoints[i].getUtilisation(simTime);
            servedByTeller[i] = servicePoints[i].getCustomersServed();
        }

        double avgUtil = 0;
        for (double util : utils) {
            avgUtil += util;
        }
        avgUtil /= NUM_TELLERS;

        double[] precheckUtils = new double[NUM_PRECHECK_POINTS];
        for (int i = 0; i < NUM_PRECHECK_POINTS; i++) {
            precheckUtils[i] = precheckPoints[i].getUtilisation(simTime);
        }

        double precheckAvgUtil = 0;
        for (double util : precheckUtils) {
            precheckAvgUtil += util;
        }
        precheckAvgUtil /= NUM_PRECHECK_POINTS;

        double[] postUtils = new double[NUM_POST_POINTS];
        for (int i = 0; i < NUM_POST_POINTS; i++) {
            postUtils[i] = postPoints[i].getUtilisation(simTime);
        }
        double consultationUtil = consultationPoint.getUtilisation(simTime);

        StringBuilder sb = new StringBuilder();
        sb.append("---- BANK SIMULATION RESULTS ----\n\n");
        sb.append("CUSTOMER FLOW:\n");
        sb.append("  Entered:             ").append(stats.arrived).append("\n");
        sb.append("  Left:                ").append(stats.served).append("\n");
        sb.append("  Rejected (full):     ").append(stats.rejected).append("\n");
        sb.append("  In queue/service:   ").append(stats.arrived - stats.served - stats.rejected).append("\n\n");
        sb.append("WAITING TIMES:\n");
        sb.append(String.format("  Avg wait (min):      %.2f%n", stats.avgWaitingTime())).append("\n");
        sb.append("QUEUE STATISTICS:\n");
        sb.append("  Max queue length:    ").append(stats.maxQueueLength).append("\n\n");
        sb.append("TELLER UTILISATION:\n");
        sb.append(String.format("  Average util:        %.1f%%%n", avgUtil * 100));
        for (int i = 0; i < NUM_TELLERS; i++) {
            sb.append(String.format("  Teller %d:            %.1f%% (served: %d)%n", i + 1, utils[i] * 100, servedByTeller[i]));
        }
        sb.append("\nOTHER SERVICE POINTS:\n");
        sb.append(String.format("  Precheck avg:        %.1f%%%n", precheckAvgUtil * 100));
        for (int i = 0; i < NUM_PRECHECK_POINTS; i++) {
            sb.append(String.format("  Precheck %d:         %.1f%% (served: %d)%n", i + 1, precheckUtils[i] * 100, precheckPoints[i].getCustomersServed()));
        }
        for (int i = 0; i < NUM_POST_POINTS; i++) {
            sb.append(String.format("  Aftercare %d:        %.1f%% (served: %d)%n", i + 1, postUtils[i] * 100, postPoints[i].getCustomersServed()));
        }
        sb.append(String.format("  Consultation:       %.1f%% (served: %d)%n", consultationUtil * 100, consultationPoint.getCustomersServed()));

        sb.append("\n").append(controller.loadHistoryReport());

        controller.showStats(sb.toString());
        controller.showEndTime(simTime);

        if (controller instanceof controller.Controller concreteController) {
            concreteController.saveResults(sb.toString());
        }
    }
}
