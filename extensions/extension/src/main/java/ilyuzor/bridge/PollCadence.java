package ilyuzor.bridge;

/**
 * Pure scheduler policy. Never schedules in a stopped/background Activity; single serial worker.
 * Preserve 0.3.6 interactive latency (12s max normal), 2s bounded catch-up, 60s cap on errors.
 */
final class PollCadence {
    private int failures, burst;
    long after(boolean connected,boolean processedCommand){
        if(!connected) {burst=0;failures=Math.min(5,failures+1);return Math.min(60,12L << (failures-1));}
        failures=0;
        if(processedCommand) {
            if(++burst<=3)return 2;
            burst=0;return 12;
        }
        burst=0;return 12;
    }
    void reset(){failures=burst=0;}
}
