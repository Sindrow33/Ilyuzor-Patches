package ilyuzor.bridge;
final class TestPollCadence {
    private static void expect(long got,long expected){if(got!=expected)throw new AssertionError(got+" != "+expected);}
    public static void main(String[] args) {
        PollCadence p=new PollCadence();
        for(long n:new long[]{12,12,12,12,12})expect(p.after(true,false),n);
        for(long n:new long[]{2,2,2,12,2})expect(p.after(true,true),n);
        for(long n:new long[]{12,24,48,60,60})expect(p.after(false,false),n);
        expect(p.after(true,false),12);
        p.reset();expect(p.after(true,true),2);
        // Optional old server fallback and adversarial/wild hints, no overflow.
        expect(p.after(true,false,0),12);expect(p.after(true,false,-100),12);
        expect(p.after(true,false,6000),6);expect(p.after(true,false,6001),7);
        expect(p.after(true,false,1),2);expect(p.after(true,false,Long.MAX_VALUE),12);
        p.reset();for(long n:new long[]{2,2,2,12,2})expect(p.after(true,true,2000),n);
        for(long n:new long[]{12,24,48,60,60})expect(p.after(false,false,1),n);
        expect(p.after(true,false,6000),6);
        expect(p.after(false,false,Long.MAX_VALUE),12);
        p.reset();expect(p.after(true,true,12000),12);
        System.out.println("PASS: optional clamped poll hints, 12s legacy fallback, bounded catch-up, error backoff");
    }
}
