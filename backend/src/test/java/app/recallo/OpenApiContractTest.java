package app.recallo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hợp đồng API: spec sinh ra từ code phải trùng với file frontend dùng để sinh kiểu TypeScript.
 * Cập nhật: {@code UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class OpenApiContractTest {

	private static final Path CONTRACT = Path.of("../frontend/src/lib/api/openapi.json");

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	MockMvc mvc;

	@Test
	void vocabularyOperationsHaveStableIds() throws Exception {
		String spec = mvc.perform(get("/api/v1/openapi.json").with(user("contract")))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		java.util.Set<String> ids = new java.util.HashSet<>();
		JSON.readTree(spec).get("paths").forEach(path -> path.forEach(op -> {
			if (op.has("operationId")) {
				ids.add(op.get("operationId").asString());
			}
		}));
		assertThat(ids).noneMatch(id -> id.matches(".*_\\d+$"));
		assertThat(ids).contains("listDecks", "getDeck", "createDeck", "updateDeck", "deleteDeck", "listEntries",
				"getEntry", "createEntry", "updateEntry", "deleteEntry", "restoreEntry", "bulkCreateEntries",
				"findDuplicateEntries");
	}

	@Test
	void openApiMatchesFrontendFile() throws Exception {
		// /api/v1/openapi.json không công khai trên production: test gọi với người dùng đã đăng nhập.
		String actual = mvc.perform(get("/api/v1/openapi.json").with(user("contract")))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		JsonNode actualTree = JSON.readTree(actual);

		if ("1".equals(System.getenv("UPDATE_OPENAPI"))) {
			Files.createDirectories(CONTRACT.getParent());
			Files.writeString(CONTRACT, JSON.writerWithDefaultPrettyPrinter().writeValueAsString(actualTree) + "\n");
			return;
		}
		assertThat(CONTRACT).as("thiếu %s — chạy với UPDATE_OPENAPI=1", CONTRACT).exists();
		assertThat(actualTree).isEqualTo(JSON.readTree(Files.readString(CONTRACT)));
	}

}
