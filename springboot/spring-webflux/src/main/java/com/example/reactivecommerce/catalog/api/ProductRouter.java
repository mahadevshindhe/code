package com.example.reactivecommerce.catalog.api;

import static org.springframework.web.reactive.function.server.RequestPredicates.accept;
import static org.springframework.web.reactive.function.server.RequestPredicates.contentType;

import com.example.reactivecommerce.catalog.api.ProductDtos.ChangePriceRequest;
import com.example.reactivecommerce.catalog.api.ProductDtos.CreateProductRequest;
import com.example.reactivecommerce.catalog.api.ProductDtos.ProductResponse;
import com.example.reactivecommerce.catalog.application.ProductService.ImportResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.RouterOperation;
import org.springdoc.core.annotations.RouterOperations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.reactive.function.server.HandlerFilterFunction;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * Routes for the catalog (functional model, ADR-012). Routing is ordinary code: nesting,
 * predicates and filters compose like functions, and the whole table is visible in one place.
 *
 * <p>Order matters: the first matching route wins. {@code /price-changes} is declared before
 * {@code /{id}}; otherwise "price-changes" would be parsed as an id.
 */
@Configuration(proxyBeanMethods = false)
public class ProductRouter {

    private static final Logger log = LoggerFactory.getLogger(ProductRouter.class);

    /*
     * springdoc cannot see inside a RouterFunction or infer anything from a ServerRequest argument,
     * so each route is described here. ApplicationIT#apiDocsDescribeTheFunctionalCatalogRoutes guards this.
     */
    @RouterOperations({
            @RouterOperation(path = "/api/v1/products/price-changes", method = RequestMethod.GET,
                    produces = MediaType.TEXT_EVENT_STREAM_VALUE,
                    operation = @Operation(operationId = "productPriceChanges", tags = "Products",
                            summary = "Live price changes (Server-Sent Events, heartbeat every 15 s)")),
            @RouterOperation(path = "/api/v1/products", method = RequestMethod.GET,
                    operation = @Operation(operationId = "listProducts", tags = "Products", summary = "List active products",
                            parameters = {
                                    @Parameter(name = "category", in = ParameterIn.QUERY),
                                    @Parameter(name = "page", in = ParameterIn.QUERY, schema = @Schema(type = "integer", minimum = "0")),
                                    @Parameter(name = "size", in = ParameterIn.QUERY, schema = @Schema(type = "integer", minimum = "1", maximum = "100")),
                                    @Parameter(name = "sort", in = ParameterIn.QUERY, description = "name|price|createdAt, optionally ,asc or ,desc")})),
            @RouterOperation(path = "/api/v1/products/{id}", method = RequestMethod.GET,
                    operation = @Operation(operationId = "getProduct", tags = "Products", summary = "Get one product (cached)",
                            parameters = @Parameter(name = "id", in = ParameterIn.PATH, required = true, schema = @Schema(type = "string", format = "uuid")),
                            responses = @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = ProductResponse.class))))),
            @RouterOperation(path = "/api/v1/products", method = RequestMethod.POST,
                    operation = @Operation(operationId = "createProduct", tags = "Products", summary = "Create a product (ADMIN)",
                            security = @SecurityRequirement(name = "bearer-jwt"),
                            requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = CreateProductRequest.class))),
                            responses = @ApiResponse(responseCode = "201", content = @Content(schema = @Schema(implementation = ProductResponse.class))))),
            @RouterOperation(path = "/api/v1/products/import", method = RequestMethod.POST,
                    operation = @Operation(operationId = "importProductFeed", tags = "Products", summary = "Import the partner catalogue feed (ADMIN)",
                            security = @SecurityRequirement(name = "bearer-jwt"),
                            parameters = @Parameter(name = "max", in = ParameterIn.QUERY, schema = @Schema(type = "integer", minimum = "1", maximum = "10000", defaultValue = "100")),
                            responses = @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = ImportResult.class))))),
            @RouterOperation(path = "/api/v1/products/{id}/price", method = RequestMethod.PUT,
                    operation = @Operation(operationId = "changeProductPrice", tags = "Products", summary = "Change a price, optimistic locking on version (ADMIN)",
                            security = @SecurityRequirement(name = "bearer-jwt"),
                            parameters = @Parameter(name = "id", in = ParameterIn.PATH, required = true, schema = @Schema(type = "string", format = "uuid")),
                            requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ChangePriceRequest.class))),
                            responses = @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = ProductResponse.class))))),
            @RouterOperation(path = "/api/v1/products/{id}", method = RequestMethod.DELETE,
                    operation = @Operation(operationId = "deactivateProduct", tags = "Products", summary = "Deactivate a product (ADMIN)",
                            security = @SecurityRequirement(name = "bearer-jwt"),
                            parameters = @Parameter(name = "id", in = ParameterIn.PATH, required = true, schema = @Schema(type = "string", format = "uuid")),
                            responses = @ApiResponse(responseCode = "204")))
    })
    @Bean
    RouterFunction<ServerResponse> productRoutes(ProductHandler handler) {
        return RouterFunctions.route()
                .path("/api/v1/products", products -> products
                        .GET("/price-changes", accept(MediaType.TEXT_EVENT_STREAM), handler::priceChanges)
                        .nest(accept(MediaType.APPLICATION_JSON), json -> json
                                .GET("", handler::list)
                                .GET("/{id}", handler::get)
                                .POST("", contentType(MediaType.APPLICATION_JSON), handler::create)
                                .POST("/import", handler::importFeed)
                                .PUT("/{id}/price", contentType(MediaType.APPLICATION_JSON), handler::changePrice)
                                .DELETE("/{id}", handler::deactivate))
                        .filter(slowRequestLogger()))
                .build();
    }

    /**
     * A route-scoped filter, the functional counterpart of a {@code WebFilter} or an interceptor.
     * Micrometer already measures latency; this only flags slow calls in the log.
     */
    private static HandlerFilterFunction<ServerResponse, ServerResponse> slowRequestLogger() {
        return (request, next) -> {
            long start = System.nanoTime();
            return next.handle(request).doOnSuccess(response -> {
                long millis = (System.nanoTime() - start) / 1_000_000;
                if (millis > 500) {
                    log.warn("Slow catalog request {} {} took {} ms", request.method(), request.path(), millis);
                }
            });
        };
    }
}
