package com.dyadyastem.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dyadyastem.dao.FragmentDao;
import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.SpeedRampConfig;

@Service
public class ExportService {

    private static final double SECONDS_PER_DAY = 86_400;

    private final ProjectDao projects;
    private final FragmentDao fragments;

    public ExportService(ProjectDao projects, FragmentDao fragments) {
        this.projects = projects;
        this.fragments = fragments;
    }

    @Transactional(readOnly = true)
    public byte[] export(UUID userId) throws IOException {
        try (Workbook workbook = new SXSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            CellStyle duration = format(workbook, "[mm]:ss");
            CellStyle date = format(workbook, "mm/dd/yyyy");
            CellStyle dateTime = format(workbook, "mm/dd/yyyy hh:mm");
            CellStyle heading = workbook.createCellStyle();
            var font = workbook.createFont();
            font.setBold(true);
            heading.setFont(font);

            Sheet projectSheet = workbook.createSheet("Проекты");
            headers(projectSheet, heading, new int[] {30, 30, 18, 42, 18, 18, 18},
                    "Название проекта", "Название песни", "Модель", "Ссылка на mp3", "Длительность", "Статус", "Создан");
            int row = 1;
            for (Project project : projects.findByUserIdNewestFirst(userId)) {
                writeProject(projectSheet.createRow(row++), project, duration, date);
            }

            Sheet fragmentSheet = workbook.createSheet("Фрагменты");
            headers(fragmentSheet, heading, new int[] {30, 28, 12, 12, 20, 20, 14, 24, 30},
                    "Проект", "Фрагмент", "Начало", "Конец", "Текущий темп, %", "Рекорд темпа, %",
                    "Открыт раз", "Последняя практика", "Speed Ramp");
            row = 1;
            for (Fragment fragment : fragments.findByUserIdRecentFirst(userId)) {
                writeFragment(fragmentSheet.createRow(row++), fragment, duration, dateTime);
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static void writeProject(Row row, Project project, CellStyle duration, CellStyle date) {
        text(row, 0, project.getName());
        text(row, 1, project.getSongTitle());
        text(row, 2, project.getModel().code());
        text(row, 3, project.getSourceUrl());
        if (project.getDurationSec() != null) {
            time(row, 4, project.getDurationSec(), duration);
        }
        text(row, 5, switch (project.getStatus()) {
            case READY -> "Готов";
            case PROCESSING -> "В обработке";
            case ERROR -> "Ошибка";
        });
        var created = row.createCell(6);
        created.setCellStyle(date);
        created.setCellValue(LocalDateTime.ofInstant(project.getCreatedAt(), ZoneOffset.UTC));
    }

    private static void writeFragment(Row row, Fragment fragment, CellStyle duration, CellStyle dateTime) {
        text(row, 0, fragment.getProject().getName());
        text(row, 1, fragment.getName());
        time(row, 2, fragment.getLoopStart(), duration);
        time(row, 3, fragment.getLoopEnd(), duration);
        row.createCell(4).setCellValue(fragment.getTempoRatio() * 100);
        row.createCell(5).setCellValue(fragment.getBestTempoRatio() * 100);
        row.createCell(6).setCellValue(fragment.getPracticeCount());
        var practiced = row.createCell(7);
        practiced.setCellStyle(dateTime);
        practiced.setCellValue(LocalDateTime.ofInstant(fragment.getLastPracticedAt(), ZoneOffset.UTC));

        SpeedRampConfig ramp = fragment.getSpeedRampConfig();
        text(row, 8, ramp == null ? "—" : "%d повт. · +%d%% · до %d%%"
                .formatted(ramp.repeatsToSpeedup(), ramp.stepPercent(), ramp.maxPercent()));
    }

    private static void headers(Sheet sheet, CellStyle style, int[] widths, String... names) {
        Row row = sheet.createRow(0);
        for (int column = 0; column < names.length; column++) {
            row.createCell(column, CellType.STRING).setCellValue(names[column]);
            row.getCell(column).setCellStyle(style);
            sheet.setColumnWidth(column, widths[column] * 256);
        }
        sheet.createFreezePane(0, 1);
    }

    private static CellStyle format(Workbook workbook, String value) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(value));
        return style;
    }

    private static void text(Row row, int column, String value) {
        if (value != null) {
            row.createCell(column, CellType.STRING).setCellValue(value);
        }
    }

    private static void time(Row row, int column, double seconds, CellStyle style) {
        var cell = row.createCell(column);
        cell.setCellStyle(style);
        cell.setCellValue(seconds / SECONDS_PER_DAY);
    }
}
