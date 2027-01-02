package ilyuzor.bridge;

/**
 * Pure scheduler policy. Never schedules in a stopped/background Activity; single serial worker.
 * Authenticated server delay hints are optional and clamped to 2–12s. Missing hints keep
 * existing 12s idle/2s catch-up; max three short catch-up polls. Errors back off to 60s.
 */
final class PollCadence {
    private int failures, burst;
    private static long seconds(long advisoryMs,long fallback){
        if(advisoryMs<=0)return fallback;
        long safe=Math.max(2000L,Math.min(12000L,advisoryMs));
        return (safe+999L)/1000L;
    }
    long after(boolean connected,boolean processedCommand){return after(connected,processedCommand,0);}
    long after(boolean connected,boolean processedCommand,long advisoryMs){
        if(!connected) {burst=0;failures=Math.min(5,failures+1);return Math.min(60,12L << (failures-1));}
        failures=0;
        if(processedCommand) {
            if(++burst<=3)return seconds(advisoryMs,2);
            burst=0;return 12;
        }
        burst=0;return seconds(advisoryMs,12);
    }
    void reset(){failures=burst=0;}
}
