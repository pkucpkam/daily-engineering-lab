package lab.basics.books;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class BooksApiTest {
    @Autowired
    private MockMvc http;

    @Test
    void addThenReadThenDelete() throws Exception {
        String location = send("{\"title\":\"Clean Code\",\"price\":250000}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        http.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Clean Code"));
        http.perform(delete(location)).andExpect(status().isNoContent());
        http.perform(get(location)).andExpect(status().isNotFound());
    }

    @Test
    void badInputIsTheClientsFault() throws Exception {
        send("{\"title\":\" \",\"price\":1}").andExpect(status().isBadRequest());
        send("{\"title\":\"x\",\"price\":-1}").andExpect(status().isBadRequest());
        send("không phải json").andExpect(status().isBadRequest());
        http.perform(get("/books/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void missingBookIsNotFoundWithAReason() throws Exception {
        http.perform(get("/books/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Không có sách 999999"));
    }

    @Test
    void wrongMethodAndWrongFormatHaveTheirOwnCodes() throws Exception {
        http.perform(delete("/books")).andExpect(status().isMethodNotAllowed()).andExpect(header().exists("Allow"));
        http.perform(post("/books").contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
    }

    private ResultActions send(String json) throws Exception {
        return http.perform(post("/books").contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
