package com.cloudtodo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 静态前端资源白名单回归：单 Jar 启动后打开 `/` 加载 Vite 构建产物不得被 401 拦截。
 * 覆盖根路径、index.html、构建生成的 /assets/** 哈希资源及 manifest 等公开文件。
 */
@SpringBootTest
@AutoConfigureMockMvc
class StaticWebAssetsTest {

    private static final Pattern ASSET_PATTERN = Pattern.compile("(?:src|href)=\"(/assets/[^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rootServesNewWebAppAnonymously() throws Exception {
        MvcResult result = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        if (body.isEmpty()) {
            // MockMvc 不执行 welcome page 的内部 forward，此处校验转发目标为 index.html
            assertEquals("index.html", result.getResponse().getForwardedUrl());
        } else {
            assertTrue(body.contains("<div id=\"root\">"), "根路径应返回新版 React 入口 HTML");
        }
    }

    @Test
    void indexHtmlServesNewReactEntryAnonymously() throws Exception {
        String html = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertTrue(html.contains("<div id=\"root\">"), "index.html 应为新版 React 入口");
        assertFalse(html.contains("/js/app.js"), "旧版原生脚本不应再被引用");
        assertFalse(html.contains("/css/styles.css"), "旧版原生样式不应再被引用");
    }

    @Test
    void builtAssetsArePubliclyAccessible() throws Exception {
        String html = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        List<String> assets = new ArrayList<>();
        Matcher matcher = ASSET_PATTERN.matcher(html);
        while (matcher.find()) {
            assets.add(matcher.group(1));
        }
        assertFalse(assets.isEmpty(), "index.html 应引用 /assets/** 构建产物");
        assertTrue(assets.stream().anyMatch(path -> path.endsWith(".js")), "应包含 /assets/*.js");
        assertTrue(assets.stream().anyMatch(path -> path.endsWith(".css")), "应包含 /assets/*.css");

        for (String asset : assets) {
            mockMvc.perform(get(asset))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void publicStaticFilesAreAccessibleAnonymously() throws Exception {
        mockMvc.perform(get("/vite.svg")).andExpect(status().isOk());
        mockMvc.perform(get("/manifest.webmanifest")).andExpect(status().isOk());
    }
}
