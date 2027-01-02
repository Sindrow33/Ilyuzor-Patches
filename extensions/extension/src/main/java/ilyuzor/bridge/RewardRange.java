package ilyuzor.bridge;

import org.json.JSONObject;

/** Native Reward.quantity + random(0,quantity_variance) inclusive, with bounded signed endpoints. */
final class RewardRange {
    static final int LIMIT=1_000_000;
    final int amount,variance;
    private RewardRange(int a,int v){amount=a;variance=v;}
    private static long integer(JSONObject p,String key)throws Exception{Object x=p.get(key);if(!(x instanceof Number))throw new IllegalArgumentException("integer_reward_required");long v=((Number)x).longValue();if(((Number)x).doubleValue()!=v)throw new IllegalArgumentException("integer_reward_required");return v;}
    static RewardRange of(long a,long v){
        if(a<-LIMIT||a>LIMIT||v<0||v>2L*LIMIT||a+v>LIMIT||(a==0&&v==0))throw new IllegalArgumentException("invalid_reward_range");
        return new RewardRange((int)a,(int)v);
    }
    static RewardRange read(JSONObject p)throws Exception{
        boolean endpoints=p.has("min")||p.has("max");
        if(endpoints){if(!p.has("min")||!p.has("max")||p.has("amount")||p.has("variance"))throw new IllegalArgumentException("choose_reward_range_or_amount_variance");long min=integer(p,"min"),max=integer(p,"max");if(min<-LIMIT||min>LIMIT||max<-LIMIT||max>LIMIT||max<min)throw new IllegalArgumentException("invalid_reward_range");return of(min,max-min);}
        return of(integer(p,"amount"),p.has("variance")?integer(p,"variance"):0);
    }
    static JSONObject describe(JSONObject out,long a,long v)throws Exception {if(v>=0&&a>=Integer.MIN_VALUE&&a<=Integer.MAX_VALUE&&v<=Integer.MAX_VALUE&&a+v<=Integer.MAX_VALUE)out.put("min",a).put("max",a+v);return out;}
}
