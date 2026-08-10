package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sierraoutfitters.agent.domain.Product;
import com.sierraoutfitters.agent.world.WorldState;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ProductSearchTool implements AgentTool {
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "for", "i", "me", "my", "of", "the", "to", "with");

    private final WorldState world;
    private final ObjectMapper json;

    public ProductSearchTool(WorldState world, ObjectMapper json) {
        this.world = world;
        this.json = json;
    }

    @Override
    public String name() {
        return "search_products";
    }

    @Override
    public String description() {
        return "Search the current Sierra Outfitters catalog for in-stock products relevant "
                + "to a customer's needs. Returns at most three ranked products.";
    }

    @Override
    public ObjectNode parameters() {
        ObjectNode schema = json.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties")
                .putObject("query")
                .put("type", "string")
                .put("description", "A concise description of the customer's product needs.");
        schema.putArray("required").add("query");
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public ProductSearchResult execute(JsonNode arguments) {
        String query = arguments.path("query").asText("");
        List<String> terms = terms(query);
        List<ScoredProduct> matches = world.productsBySku().values().stream()
                .filter(product -> product.inventory() > 0)
                .map(product -> new ScoredProduct(product, score(product, terms)))
                .filter(match -> match.score() > 0)
                .sorted(Comparator.comparingInt(ScoredProduct::score).reversed()
                        .thenComparing(match -> match.product().sku()))
                .limit(3)
                .toList();

        if (matches.isEmpty()) {
            return ProductSearchResult.empty(query);
        }
        List<ProductMatch> products = matches.stream()
                .map(ScoredProduct::product)
                .map(product -> new ProductMatch(
                        product.sku(),
                        product.name(),
                        product.inventory(),
                        product.description(),
                        product.tags()))
                .toList();
        return ProductSearchResult.found(query, products);
    }

    private static List<String> terms(String query) {
        return Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(term -> term.length() > 1)
                .filter(term -> !STOP_WORDS.contains(term))
                .distinct()
                .toList();
    }

    private static int score(Product product, List<String> terms) {
        String sku = product.sku().toLowerCase(Locale.ROOT);
        String name = product.name().toLowerCase(Locale.ROOT);
        String description = product.description().toLowerCase(Locale.ROOT);
        List<String> tags = product.tags().stream()
                .map(tag -> tag.toLowerCase(Locale.ROOT))
                .toList();

        int score = 0;
        for (String term : terms) {
            if (sku.equals(term)) {
                score += 20;
            }
            if (name.contains(term)) {
                score += 5;
            }
            if (tags.stream().anyMatch(tag -> tag.contains(term))) {
                score += 4;
            }
            if (description.contains(term)) {
                score += 1;
            }
        }
        return score;
    }

    private record ScoredProduct(Product product, int score) {}
}
