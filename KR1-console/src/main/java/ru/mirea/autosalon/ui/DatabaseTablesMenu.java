package ru.mirea.autosalon.ui;

import ru.mirea.autosalon.repository.DatabaseTable;
import ru.mirea.autosalon.repository.jdbc.DatabaseTableRepository;

/**
 * Меню «Вывести таблицы базы данных»: содержимое таблиц и их структура (столбцы, ключи, ограничения).
 */
public class DatabaseTablesMenu extends AbstractMenu {

    private final DatabaseTableRepository tableRepository;

    public DatabaseTablesMenu(ConsoleInput input, DatabaseTableRepository tableRepository) {
        super("ТАБЛИЦЫ БАЗЫ ДАННЫХ", input);
        this.tableRepository = tableRepository;
        for (DatabaseTable table : DatabaseTable.values()) {
            addItem("Таблица " + table.getTableName() + " (" + table.getDescription() + ")",
                    () -> ConsoleView.printTableData(tableRepository.loadContent(table)));
        }
        addItem("Все таблицы", this::printAllTables);
        addItem("Структура таблиц: столбцы, ключи и ограничения", this::printStructure);
    }

    private void printAllTables() {
        for (DatabaseTable table : DatabaseTable.values()) {
            ConsoleView.printTableData(tableRepository.loadContent(table));
            System.out.println();
        }
    }

    private void printStructure() {
        for (DatabaseTable table : DatabaseTable.values()) {
            ConsoleView.printTableData(tableRepository.loadStructure(table));
            ConsoleView.printConstraints(tableRepository.loadConstraints(table));
            System.out.println();
        }
    }
}
