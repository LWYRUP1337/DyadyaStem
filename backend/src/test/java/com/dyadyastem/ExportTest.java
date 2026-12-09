package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIterable;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.User;
import com.dyadyastem.security.TokenService;

@AutoConfigureMockMvc
class ExportTest extends PostgresTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserDao users;
    @Autowired TokenService tokens;

    @Test
    void downloadsOnlyOwnProjectsAndFragmentsAsTypedExcelCells() throws Exception {
        UUID owner = newUser();
        UUID ready = project(owner, "=1+1", "+Название песни", "ready", "htdemucs_6s",
                "https://example.com/ready.mp3", 193, "2026-12-08T14:30:00Z");
        UUID processing = project(owner, "Файл", null, "processing", "htdemucs", null, null, "2026-12-09T15:00:00Z");
        UUID foreign = project(newUser(), "Чужой проект", null, "error", "htdemucs", null, null, "2026-12-09T16:00:00Z");
        fragment(ready, "=2+2", """
                {"repeats_to_speedup":3,"step_percent":5,"max_percent":150}
                """, "2026-12-09T15:30:00Z");
        fragment(processing, "Начало", null, "2026-12-09T15:00:00Z");
        fragment(foreign, "Чужой фрагмент", null, "2026-12-09T16:00:00Z");

        byte[] body = download(owner);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(body))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
            assertThat(workbook.getSheetName(0)).isEqualTo("Проекты");
            assertThat(workbook.getSheetName(1)).isEqualTo("Фрагменты");
            var projects = workbook.getSheetAt(0);
            var fragments = workbook.getSheetAt(1);
            assertThat(projects.getLastRowNum()).isEqualTo(2);
            assertThat(fragments.getLastRowNum()).isEqualTo(2);
            assertThatIterable(projects.getRow(0)).extracting(Cell::getStringCellValue).containsExactly(
                    "Название проекта", "Название песни", "Модель", "Ссылка на mp3", "Длительность", "Статус", "Создан");
            assertThatIterable(fragments.getRow(0)).extracting(Cell::getStringCellValue).containsExactly(
                    "Проект", "Фрагмент", "Начало", "Конец", "Текущий темп, %", "Рекорд темпа, %",
                    "Открыт раз", "Последняя практика", "Speed Ramp");

            var format = new DataFormatter(Locale.ROOT);
            Row readyRow = projects.getRow(2);
            assertThat(readyRow.getCell(0).getCellType()).isEqualTo(CellType.STRING);
            assertThat(readyRow.getCell(0).getStringCellValue()).isEqualTo("=1+1");
            assertThat(readyRow.getCell(1).getStringCellValue()).isEqualTo("+Название песни");
            assertThat(readyRow.getCell(2).getStringCellValue()).isEqualTo("htdemucs_6s");
            assertThat(readyRow.getCell(3).getStringCellValue()).isEqualTo("https://example.com/ready.mp3");
            assertThat(format.formatCellValue(readyRow.getCell(4))).isEqualTo("03:13");
            assertThat(readyRow.getCell(5).getStringCellValue()).isEqualTo("Готов");
            assertThat(format.formatCellValue(readyRow.getCell(6))).isEqualTo("12/08/2026");
            assertThat(projects.getRow(1).getCell(3)).isNull();
            assertThat(projects.getRow(1).getCell(5).getStringCellValue()).isEqualTo("В обработке");

            Row fragment = fragments.getRow(1);
            assertThat(fragment.getCell(0).getStringCellValue()).isEqualTo("=1+1");
            assertThat(fragment.getCell(1).getCellType()).isEqualTo(CellType.STRING);
            assertThat(fragment.getCell(1).getStringCellValue()).isEqualTo("=2+2");
            assertThat(format.formatCellValue(fragment.getCell(2))).isEqualTo("01:24");
            assertThat(format.formatCellValue(fragment.getCell(3))).isEqualTo("01:50");
            assertThat(fragment.getCell(4).getNumericCellValue()).isEqualTo(85);
            assertThat(fragment.getCell(5).getNumericCellValue()).isCloseTo(110, within(0.000001));
            assertThat(fragment.getCell(6).getNumericCellValue()).isEqualTo(3);
            assertThat(format.formatCellValue(fragment.getCell(7))).isEqualTo("12/09/2026 15:30");
            assertThat(fragment.getCell(8).getStringCellValue()).isEqualTo("3 повт. · +5% · до 150%");
            assertThat(fragments.getRow(2).getCell(8).getStringCellValue()).isEqualTo("—");
        }
    }

    @Test
    void requiresAuthenticationAndSupportsEmptyExports() throws Exception {
        mvc.perform(get("/export")).andExpect(status().isUnauthorized());
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(download(newUser())))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);
            assertThat(workbook.getSheetAt(0).getLastRowNum()).isZero();
            assertThat(workbook.getSheetAt(1).getLastRowNum()).isZero();
        }
    }

    private byte[] download(UUID userId) throws Exception {
        return mvc.perform(get("/export").header("Authorization", "Bearer " + tokens.issue(userId))
                        .header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        matchesPattern("attachment; filename=\"dyadyastem_export_\\d{2}-\\d{2}-\\d{4}\\.xlsx\"")))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("Content-Disposition")))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private UUID newUser() {
        return users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
    }

    private UUID project(UUID owner, String name, String songTitle, String status, String model,
            String url, Integer duration, String created) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into projects (id, user_id, name, song_title, status, model, source_url, duration_sec, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                """, id, owner, name, songTitle, status, model, url, duration, created);
        return id;
    }

    private void fragment(UUID project, String name, String ramp, String practiced) {
        jdbc.update("""
                insert into fragments (id, project_id, name, loop_start, loop_end, tempo_ratio, best_tempo_ratio,
                    practice_count, speed_ramp_config, last_practiced_at)
                values (?, ?, ?, 84, 110, 0.85, 1.1, 3, ?::jsonb, ?::timestamptz)
                """, UUID.randomUUID(), project, name, ramp, practiced);
    }
}
