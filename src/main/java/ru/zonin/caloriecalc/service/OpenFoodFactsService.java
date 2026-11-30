package ru.zonin.caloriecalc.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import ru.zonin.caloriecalc.dto.CatalogDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Клиент открытого API Open Food Facts (Search-a-licious + классический API)
 * для поиска продуктов по названию и штрихкоду с получением КБЖУ.
 */
@Service
public class OpenFoodFactsService {

    private static final String USER_AGENT = "CalorieCalcServer/1.0 (https://github.com/Apehovesrame/calorie-calc)";
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private record CacheEntry(long expiresAtMs, List<CatalogDtos.ExternalFoodItemDto> items) {}

    private final Map<String, CacheEntry> searchCache = new ConcurrentHashMap<>();

    public List<CatalogDtos.ExternalFoodItemDto> searchProducts(String query) {
        String cleanQuery = query == null ? "" : query.trim();
        if (cleanQuery.length() < 2) {
            throw new BusinessValidationException("Введите минимум 2 символа для поиска в Open Food Facts");
        }
        String cacheKey = cleanQuery.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CacheEntry cached = searchCache.get(cacheKey);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.items();
        }

        String encoded = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8);
        // 1. Основной быстрый поисковик Search-a-licious
        String primaryUrl = "https://search.openfoodfacts.org/search?q=" + encoded
            + "&page_size=40&fields=code,product_name,product_name_ru,generic_name_ru,brands,categories_tags,nutriments,serving_quantity";
        String primaryBody = executeGet(primaryUrl);
        List<CatalogDtos.ExternalFoodItemDto> results = primaryBody == null ? List.of() : parseSearchJson(primaryBody);

        // 2. Fallback на классический cgi/search.pl, если основной ничего не вернул
        if (results.isEmpty()) {
            String fallbackUrl = "https://ru.openfoodfacts.org/cgi/search.pl?search_terms=" + encoded
                + "&search_simple=1&action=process&json=1&page_size=25"
                + "&fields=code,product_name,product_name_ru,generic_name_ru,brands,categories_tags,nutriments,serving_quantity";
            String fallbackBody = executeGet(fallbackUrl);
            if (fallbackBody != null) {
                results = parseSearchJson(fallbackBody);
            }
        }

        if (!results.isEmpty()) {
            if (searchCache.size() > 80) {
                searchCache.clear();
            }
            searchCache.put(cacheKey, new CacheEntry(now + CACHE_TTL_MS, results));
        }
        return results;
    }

    public Optional<CatalogDtos.ExternalFoodItemDto> lookupByBarcode(String barcode) {
        String clean = barcode == null ? "" : barcode.replaceAll("[^A-Za-z0-9]", "").trim();
        if (clean.length() < 4) {
            return Optional.empty();
        }
        String url = "https://world.openfoodfacts.org/api/v2/product/"
            + URLEncoder.encode(clean, StandardCharsets.UTF_8)
            + ".json?fields=code,status,product";
        String body = executeGet(url);
        return body == null ? Optional.empty() : parseBarcodeJson(clean, body);
    }

    public static Optional<CatalogDtos.ExternalFoodItemDto> parseBarcodeJson(String barcode, String rawJson) {
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            if (root == null || root.path("status").asInt(0) != 1) {
                return Optional.empty();
            }
            return parseProductNode(barcode, root.get("product"));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public static List<CatalogDtos.ExternalFoodItemDto> parseSearchJson(String rawJson) {
        List<CatalogDtos.ExternalFoodItemDto> items = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            if (root == null) return items;
            JsonNode products = root.get("hits");
            if (products == null || !products.isArray()) {
                products = root.get("products");
            }
            if (products == null || !products.isArray()) {
                return items;
            }
            for (JsonNode node : products) {
                Optional<CatalogDtos.ExternalFoodItemDto> parsed = parseProductNode(null, node);
                if (parsed.isEmpty()) continue;
                CatalogDtos.ExternalFoodItemDto dto = parsed.get();
                if (dto.caloriesPer100g() == 0.0
                    && dto.proteinPer100g() == 0.0
                    && dto.fatPer100g() == 0.0
                    && dto.carbsPer100g() == 0.0) {
                    continue;
                }
                String dedupKey = dto.barcode() != null && !dto.barcode().isBlank()
                    ? "B:" + dto.barcode()
                    : "N:" + dto.name().toLowerCase(Locale.ROOT);
                if (seenKeys.add(dedupKey)) {
                    items.add(dto);
                }
            }
        } catch (Exception ignored) {
            // Возвращаем уже разобранные элементы
        }
        return items;
    }

    private static Optional<CatalogDtos.ExternalFoodItemDto> parseProductNode(String fallbackBarcode, JsonNode product) {
        if (product == null || !product.isObject()) {
            return Optional.empty();
        }
        String code = firstNonBlank(optText(product, "code"), fallbackBarcode);
        String brand = extractBrand(product.get("brands"));
        String rawName = firstNonBlank(
            optText(product, "product_name_ru"),
            optText(product, "product_name"),
            optText(product, "generic_name_ru"),
            optText(product, "generic_name"),
            brand
        );
        if (rawName == null && code == null) {
            return Optional.empty();
        }
        if (rawName == null) {
            rawName = "Продукт " + code;
        }
        String fullName = decodeBasicHtmlEntities(rawName).replaceAll("\\s+", " ").trim();
        if (brand != null && !brand.isBlank()
            && !fullName.toLowerCase(Locale.ROOT).contains(brand.toLowerCase(Locale.ROOT))
            && fullName.length() < 65) {
            fullName = fullName + " (" + brand + ")";
        }
        if (fullName.length() > 118) {
            fullName = fullName.substring(0, 118).trim();
        }
        if (fullName.length() < 2) {
            return Optional.empty();
        }

        JsonNode nutr = product.path("nutriments");
        Double kcal = firstPositiveOrZero(
            optDouble(nutr, "energy-kcal_100g"),
            optDouble(nutr, "energy-kcal_value"),
            optDouble(nutr, "energy-kj_100g") != null ? optDouble(nutr, "energy-kj_100g") / 4.184 : null,
            optDouble(nutr, "energy_100g") != null ? optDouble(nutr, "energy_100g") / 4.184 : null
        );
        double calVal = clamp(round1(kcal != null ? kcal : 0.0), 0.0, 950.0);
        double protVal = clamp(round1(orZero(optDouble(nutr, "proteins_100g"))), 0.0, 100.0);
        double fatVal = clamp(round1(orZero(optDouble(nutr, "fat_100g"))), 0.0, 100.0);
        double carbVal = clamp(round1(orZero(optDouble(nutr, "carbohydrates_100g"))), 0.0, 100.0);
        double fibVal = clamp(round1(orZero(optDouble(nutr, "fiber_100g"))), 0.0, 100.0);

        Double servingRaw = optDouble(product, "serving_quantity");
        int serving = servingRaw != null
            ? (int) Math.max(10, Math.min(1000, Math.round(servingRaw)))
            : 100;

        String categoryName = resolveRussianCategoryName(product.path("categories_tags"), fullName);

        return Optional.of(new CatalogDtos.ExternalFoodItemDto(
            code,
            fullName,
            brand,
            categoryName,
            calVal,
            protVal,
            fatVal,
            carbVal,
            fibVal,
            serving
        ));
    }

    private static String extractBrand(JsonNode brandsNode) {
        if (brandsNode == null || brandsNode.isNull()) return null;
        String raw = null;
        if (brandsNode.isArray() && !brandsNode.isEmpty()) {
            raw = brandsNode.get(0).asText("");
        } else if (brandsNode.isValueNode()) {
            raw = brandsNode.asText("");
            if (raw.contains(",")) raw = raw.split(",")[0];
        }
        if (raw == null) return null;
        String clean = decodeBasicHtmlEntities(raw).trim();
        int colonIdx = clean.indexOf(':');
        if (colonIdx > 0 && colonIdx <= 3) {
            clean = clean.substring(colonIdx + 1);
        }
        clean = clean.replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) return null;
        String[] words = clean.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static String decodeBasicHtmlEntities(String text) {
        if (text == null) return "";
        return text
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">");
    }

    private static String resolveRussianCategoryName(JsonNode tagsNode, String productName) {
        StringBuilder sb = new StringBuilder(productName.toLowerCase(Locale.ROOT));
        if (tagsNode != null && tagsNode.isArray()) {
            for (JsonNode t : tagsNode) {
                sb.append(' ').append(t.asText("").toLowerCase(Locale.ROOT));
            }
        }
        String text = sb.toString();
        if (containsAny(text, "пельмен", "вареник", "котлет", "блин", "сырник", "пицц", "плов", "готовые")) {
            return "Готовые блюда";
        }
        if (containsAny(text, "dairies", "milk", "cheese", "yogurt", "kefir", "eggs", "кефир", "молоко", "творог", "сыр", "сметан", "ряженк", "йогурт", "яйц")) {
            return "Молочные и яйца";
        }
        if (containsAny(text, "meats", "poultry", "chicken", "turkey", "beef", "pork", "курин", "индейк", "говяд", "свинин", "ветчин", "колбас", "сосиск", "фарш")) {
            return "Мясо и птица";
        }
        if (containsAny(text, "fish", "seafood", "salmon", "tuna", "shrimp", "лосос", "тунец", "треск", "форел", "кревет", "сельд", "кальмар", "рыб")) {
            return "Рыба и морепродукты";
        }
        if (containsAny(text, "beverages", "drinks", "juice", "coffee", "tea", "water", "сок", "кофе", "чай", "напит", "квас", "вода")) {
            return "Напитки";
        }
        if (containsAny(text, "bread", "bakery", "biscuit", "хлеб", "хлебц", "батон", "лаваш", "булоч")) {
            return "Хлеб и выпечка";
        }
        if (containsAny(text, "cereal", "pasta", "rice", "oats", "grain", "круп", "овсян", "греч", "рис", "макарон", "мюсли", "гранол")) {
            return "Крупы и злаки";
        }
        if (containsAny(text, "chocolate", "sweet", "candy", "snack", "bar", "шоколад", "батончик", "зефир", "мармелад", "пастил", "печень", "мёд", "мед", "сырок", "морожен")) {
            return "Сладости и перекусы";
        }
        if (containsAny(text, "nuts", "oils", "sauces", "seed", "орех", "миндал", "масл", "соус", "кетчуп", "майонез", "семеч", "паста арахис")) {
            return "Орехи, масла, соусы";
        }
        if (containsAny(text, "legumes", "beans", "lentil", "mushroom", "фасол", "нут", "чечевиц", "горош", "гриб", "шампиньон", "хумус", "тофу")) {
            return "Бобовые и грибы";
        }
        if (containsAny(text, "fruit", "berry", "apple", "banana", "яблок", "банан", "груш", "апельсин", "ягод", "клубник", "виноград")) {
            return "Фрукты и ягоды";
        }
        if (containsAny(text, "vegetable", "tomato", "potato", "cucumber", "овощ", "помидор", "огур", "броккол", "капуст", "картоф", "морков")) {
            return "Овощи и зелень";
        }
        return "Готовые блюда";
    }

    private static boolean containsAny(String text, String... keys) {
        for (String key : keys) {
            if (text.contains(key)) return true;
        }
        return false;
    }

    private String executeGet(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response.body();
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String optText(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull() || !child.isValueNode()) return null;
        String txt = child.asText("").trim();
        return txt.isEmpty() ? null : txt;
    }

    private static Double optDouble(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) return null;
        if (child.isNumber()) {
            double v = child.asDouble();
            return Double.isFinite(v) && v >= 0.0 ? v : null;
        }
        if (child.isTextual()) {
            try {
                double v = Double.parseDouble(child.asText().replace(',', '.').trim());
                return Double.isFinite(v) && v >= 0.0 ? v : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private static Double firstPositiveOrZero(Double... values) {
        for (Double v : values) {
            if (v != null && Double.isFinite(v) && v >= 0.0) return v;
        }
        return null;
    }

    private static double orZero(Double v) {
        return v == null ? 0.0 : v;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
