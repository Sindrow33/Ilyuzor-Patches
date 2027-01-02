package ilyuzor.bridge;

import org.json.JSONArray;
import org.json.JSONObject;

/** Runtime allowlist derived only from installed Morphe hooks, never remote request flags. */
public final class ModuleCapabilities {
    private static volatile boolean diagnostics,shop,tasks,achievements,attributes,appearance,backup;
    // Local UI option only: never advertised to remote command metadata.
    private static volatile boolean localProfileAvatar;
    private static volatile boolean focus;
    private ModuleCapabilities() {}
    /**
     * Dedicated bytecode installation point. Optional patches inject marker calls into this body.
     * Always invoked before Bridge starts; contains no runtime input or configuration.
     */
    public static void install(){}
    public static void diagnostics(){diagnostics=true;}
    public static void shop(){shop=true;}
    public static void tasks(){tasks=true;}
    public static void achievements(){achievements=true;}
    public static void attributes(){attributes=true;}
    public static void appearance(){appearance=true;}
    public static void backup(){backup=true;}
    public static void focus(){focus=true;}
    public static boolean hasFocus(){return focus;}
    public static void localProfileAvatar(){localProfileAvatar=true;}
    public static boolean hasLocalProfileAvatar(){return localProfileAvatar;}
    public static boolean hasDiagnostics(){return diagnostics;}
    public static boolean hasTasks(){return tasks;}
    public static boolean hasAchievements(){return achievements;}
    public static boolean hasShop(){return shop;}
    public static JSONArray metadata(){
        JSONArray a=new JSONArray().put("core");
        if(diagnostics)a.put("diagnostics");if(shop)a.put("shop");
        if(tasks)a.put("tasks");if(achievements)a.put("achievements");if(attributes)a.put("attributes");
        if(appearance)a.put("appearance");if(backup)a.put("backup");if(focus)a.put("focus");
        return a;
    }
    private static boolean kind(String k){
        switch(k){
            case "task":return tasks;
            case "achievement":return achievements;
            case "item":case "shop":return shop;
            case "attribute":return attributes;
            default:return false;
        }
    }
    public static boolean allows(String op,JSONObject p){
        if(op==null)return false;
        switch(op){
            case "focus.list":case "focus.get":case "focus.rewards_preview":case "focus.create":case "focus.update":return focus;
            case "diagnostics.list":case "diagnostics.connection":return diagnostics;
            case "backup.ready":case "backup.status":case "backup.start":case "backup.media_start":return backup;
            case "images.list":case "images.preview":case "images.snapshot":case "images.attach":
                return appearance&&p!=null&&(("task".equals(p.optString("kind",""))&&tasks)||("attribute".equals(p.optString("kind",""))&&attributes)||("item".equals(p.optString("kind",""))&&shop));
            case "images.replace_blob":
                // HQ replacement handles only task/item, and requires both installed modules.
                return appearance&&p!=null&&(("task".equals(p.optString("kind",""))&&tasks)||("item".equals(p.optString("kind",""))&&shop));
            case "entities.delete_preview":case "entities.delete":case "groups.create":return p!=null&&kind(p.optString("kind",""));
            // Native dispatch queries only the selected sections.
            case "categories.list":return tasks||shop||achievements;
            case "categories.task_create":
            case "tasks.list":case "tasks.create":case "tasks.update":case "tasks.complete":case "tasks.schedule_get":case "tasks.schedule_set":
            case "subtasks.list":case "subtasks.complete":case "subtasks.create":case "subtasks.update":case "subtasks.complete_batch":case "moods.list":case "tasks.reflect":
            case "tasks.reward_refresh":case "tasks.rewards_list":case "tasks.rewards_set":case "tasks.reward_edit":return tasks;
            case "categories.achievement_create":case "categories.achievement_create_batch":
            case "achievements.list":case "achievements.create":case "achievements.create_batch":
            case "achievements.update":case "achievements.complete":case "achievements.rewards_list":
            case "achievements.rewards_set":case "achievements.reward_edit":return achievements;
            case "currencies.settings":case "currencies.list":case "currencies.info":case "currencies.create":case "currencies.update":case "currencies.move":case "currencies.settings_preview":case "currencies.settings_update":case "currencies.delete_preview":case "currencies.delete":
            case "categories.shop_create":case "inventory.adjust":case "inventory.list":case "inventory.normalize_negative":
            case "categories.shop_info":case "categories.shop_group_info":
            case "categories.shop_update":case "categories.shop_group_update":
            case "categories.shop_delete":case "categories.shop_group_delete":
            case "shop.output_get":case "shop.output_edit":
            case "shop.effects_list":case "shop.effect_edit":
            case "shop.price":case "shop.list":case "shop.create":case "shop.update":return shop;
            case "attributes.list":case "attributes.dependencies":case "attributes.create":case "attributes.update":
            case "attributes.status_model_create":case "attributes.status_model_update":case "attributes.value_set":case "attributes.status_model_bind":return attributes;
            default:return false;
        }
    }
}
