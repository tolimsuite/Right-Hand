package com.righthand.apidocs;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class OpenApiDocumentValidatorTest {

  private static final String VERSION =
      Objects.requireNonNull(
          System.getProperty("right-hand.app.version"), "right-hand.app.version is not set");
  private static final String PREFIX = "/apis/right-hand.tolim.cn/" + VERSION;

  private final OpenApiDocumentValidator validator =
      new OpenApiDocumentValidator(JsonMapper.builder().build());

  @TempDir Path temporaryDirectory;

  @Test
  void validatesTheCommittedDocument() {
    Path document = Path.of("openapi/v3_0/apis_api_" + VERSION + ".json");

    assertThatCode(() -> validator.validate(document, PREFIX, VERSION))
        .doesNotThrowAnyException();
  }

  @Test
  void acceptsAValidDocument() throws Exception {
    Path document = write(validDocument());

    assertThatCode(() -> validator.validate(document, PREFIX, VERSION))
        .doesNotThrowAnyException();
  }

  @Test
  void acceptsLegitimatePathsContainingErrorAsPartOfASegment() throws Exception {
    Path document =
        write(
            validDocument()
                .replace(PREFIX + "/users", PREFIX + "/provider-error-rules/error-codes"));

    assertThatCode(() -> validator.validate(document, PREFIX, VERSION))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsForbiddenPathSegments() throws Exception {
    Path document = write(validDocument().replace(PREFIX + "/users", PREFIX + "/actuator"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Forbidden path segment");
  }

  @Test
  void acceptsProtocolDiscoveryOutsideTheApiPrefix() throws Exception {
    String json =
        validDocument()
            .replace(
                "\"paths\": {",
                "\"paths\": {\n        \"/.well-known/openid-configuration\": {"
                    + "\"get\": {\"operationId\": \"getDiscovery\","
                    + "\"responses\": {\"200\": {\"description\": \"OK\"}}}},");
    Path document = write(json);

    assertThatCode(() -> validator.validate(document, PREFIX, VERSION))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsPathsOutsideTheApiPrefix() throws Exception {
    Path document = write(validDocument().replace(PREFIX + "/users", "/users"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Path outside");
  }

  @Test
  void rejectsPathsThatRepeatTheApiPrefix() throws Exception {
    Path document = write(validDocument().replace(PREFIX + "/users", PREFIX + PREFIX + "/users"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Path repeats");
  }

  @Test
  void rejectsAMissingPathParameter() throws Exception {
    Path document = write(validDocument().replace(PREFIX + "/users", PREFIX + "/users/{id}"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Missing path parameters");
  }

  @Test
  void rejectsAnUnresolvedSchema() throws Exception {
    Path document =
        write(
            validDocument()
                .replace("#/components/schemas/User", "#/components/schemas/Missing"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Unresolved schema references");
  }

  @Test
  void rejectsAnUnreferencedSchema() throws Exception {
    Path document =
        write(
            validDocument()
                .replace(
                    "\"User\": {\"type\": \"object\"}",
                    "\"User\": {\"type\": \"object\"}, \"Unused\": {\"type\": \"object\"}"));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Unreferenced schemas");
  }

  @Test
  void rejectsAnAutomaticOperationIdSuffix() throws Exception {
    Path document = write(validDocument().replace("\"listUsers\"", "\"listUsers_2\""));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Auto-generated operationId");
  }

  @Test
  void rejectsABlankTag() throws Exception {
    Path document = write(validDocument().replace("\"Users\"", "\"\""));

    assertThatThrownBy(() -> validator.validate(document, PREFIX, VERSION))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("blank tag");
  }

  private Path write(String json) throws Exception {
    Path document = temporaryDirectory.resolve("openapi.json");
    Files.writeString(document, json);
    return document;
  }

  private static String validDocument() {
    return """
            {
              "openapi": "3.0.1",
              "info": {"title": "Right-Hand", "version": "%s"},
              "paths": {
                "%s/users": {
                  "get": {
                    "operationId": "listUsers",
                    "tags": ["Users"],
                    "responses": {
                      "200": {
                        "description": "OK",
                        "content": {
                          "application/json": {
                            "schema": {"$ref": "#/components/schemas/User"}
                          }
                        }
                      }
                    }
                  }
                }
              },
              "components": {
                "schemas": {
                  "User": {"type": "object"}
                }
              }
            }
            """.formatted(VERSION, PREFIX);
  }
}
