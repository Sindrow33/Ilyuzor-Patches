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
    }
}
