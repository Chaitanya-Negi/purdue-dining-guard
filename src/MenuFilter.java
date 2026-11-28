import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.regex.Pattern;

public class MenuFilter {

    public enum FilterResult {
        SAFE,
        UNSAFE,
        UNKNOWN
    }

    private static final Set<String> SUPPORTED_ALLERGENS = Set.of(
            "coconut",
            "eggs",
            "fish",
            "gluten",
            "milk",
            "peanuts",
            "sesame",
            "shellfish",
            "soy",
            "tree nuts",
            "wheat"
    );

    // restrictions checked by searching the ingredient text
    private static final Map<String, List<String>> INGREDIENT_KEYWORDS = Map.of(
            "beef", List.of("beef", "veal"),
            "pork", List.of("pork", "bacon", "ham", "lard", "prosciutto", "pancetta")
    );

    public static boolean hasIngredientRestrictions(List<String> avoid) {

        if (avoid == null) {
            return false;
        }

        for (String restriction : avoid) {

            if (restriction != null
                    && INGREDIENT_KEYWORDS.containsKey(normalize(restriction))) {
                return true;
            }
        }

        return false;
    }

    public static List<String> getUnsupportedRestrictions(List<String> avoid) {

        List<String> unsupported = new ArrayList<>();

        if (avoid == null) {
            return unsupported;
        }

        for (String restriction : avoid) {

            if (restriction == null || restriction.isBlank()) {
                continue;
            }

            String name = normalize(restriction);

            if (!SUPPORTED_ALLERGENS.contains(name)
                    && !INGREDIENT_KEYWORDS.containsKey(name)
                    && !unsupported.contains(name)) {
                unsupported.add(name);
            }
        }

        return unsupported;
    }

    public static FilterResult checkItem(
            MenuParser.Item item,
            List<String> avoid,
            boolean requireVegetarian) {

        return checkItem(item, avoid, requireVegetarian, null);
    }

    public static FilterResult checkItem(
            MenuParser.Item item,
            List<String> avoid,
            boolean requireVegetarian,
            String ingredientText) {

        if (item == null || avoid == null) {
            return FilterResult.UNKNOWN;
        }

        List<String> cleanedAvoid = new ArrayList<>();

        for (String restriction : avoid) {
            if (restriction != null && !restriction.isBlank()) {
                cleanedAvoid.add(normalize(restriction));
            }
        }

        avoid = cleanedAvoid;

        List<String> allergenRestrictions = new ArrayList<>();
        List<String> ingredientRestrictions = new ArrayList<>();

        for (String restriction : avoid) {

            if (INGREDIENT_KEYWORDS.containsKey(restriction)) {
                ingredientRestrictions.add(restriction);

            } else if (SUPPORTED_ALLERGENS.contains(restriction)) {
                allergenRestrictions.add(restriction);
            }
        }

        boolean hasUnknownRestriction =
                !getUnsupportedRestrictions(avoid).isEmpty();

        boolean hasIngredientText =
                ingredientText != null && !ingredientText.isBlank();

        // check ingredient text
        if (hasIngredientText) {

            for (String restriction : ingredientRestrictions) {

                if (mentionsKeyword(
                        ingredientText,
                        INGREDIENT_KEYWORDS.get(restriction))) {
                    // confirmed ingredient match always ----> UNSAFE
                    return FilterResult.UNSAFE;
                }
            }
        }

        // check allergen info
        if (item.Allergens == null || item.Allergens.isEmpty()) {

            if (!allergenRestrictions.isEmpty()) {
                return FilterResult.UNKNOWN;
            }

        } else {

            for (MenuParser.Allergen allergen : item.Allergens) {

                if (allergen == null || allergen.Name == null) {
                    continue;
                }

                String name = normalize(allergen.Name);

                if (name.equals("vegetarian") || name.equals("vegan")) {
                    continue;
                }

                if (allergen.Value && avoid.contains(name)) {
                    // confirmed allergen match always ----> UNSAFE
                    return FilterResult.UNSAFE;
                }
            }
        }

        // check vegetarian requirement
        if (requireVegetarian) {

            if (!item.NutritionReady || item.IsVegetarian == null) {
                return FilterResult.UNKNOWN;
            }

            if (!item.IsVegetarian) {
                return FilterResult.UNSAFE;
            }
        }

        // unknown for anything that is not supported yet
        if (hasUnknownRestriction || !item.NutritionReady) {
            return FilterResult.UNKNOWN;
        }

        // ingredient text verified or not
        if (!ingredientRestrictions.isEmpty() && !hasIngredientText) {
            return FilterResult.UNKNOWN;
        }

        return FilterResult.SAFE;
    }

    // entire word matching to avoid
    private static boolean mentionsKeyword(
            String ingredientText,
            List<String> keywords) {

        String text = ingredientText.toLowerCase();

        for (String keyword : keywords) {

            Pattern pattern = Pattern.compile(
                    "\\b" + Pattern.quote(keyword) + "\\b"
            );

            if (pattern.matcher(text).find()) {
                return true;
            }
        }

        return false;
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase();
    }
}