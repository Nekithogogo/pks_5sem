package ru.mirea.autosalon.util;

import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;

public interface DataExporter {
    DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    String getFormatName();

    List<Path> export(ExportData data, Path directory);

    default String buildBaseFileName(ExportData data) {
        return "autosalon_testdrive_" + FILE_TIMESTAMP.format(data.getGeneratedAt());
    }
}
