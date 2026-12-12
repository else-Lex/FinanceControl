using System; // Подключение пространства имен System для использования базовых классов .NET
using System.Collections.Generic; // Подключение пространства имен System.Collections.Generic для использования коллекций, таких как List
using System.Text; // Подключение пространства имен System для использования базовых классов .NET
using SQLite; // Подключение пространства имен SQLite для работы с базой данных SQLite
using FinanceControl.models; // Подключение пространства имен FinanceControl.models для использования класса Transaction

namespace FinanceControl.data;

// <summary>
public class FinanceDatabase
{
    // Объект для работы с базой данных SQLite
    private readonly SQLiteAsyncConnection _database; 
    // Задача для инициализации базы данных, чтобы убедиться, что таблицы созданы перед выполнением операций
    private readonly Task _initialization;

    // Конструктор класса FinanceDatabase, который инициализирует подключение к базе данных и создает таблицу для транзакций
    public FinanceDatabase()
    {
        // Получение пути к каталогу данных приложения, делается самостоятельно в зависимости от платформы
        string path = Path.Combine(
            FileSystem.AppDataDirectory,
            "finance.db3"
        );

        // Создание асинхронного подключения к базе данных SQLite
        _database = new SQLiteAsyncConnection(path);
        // Создание таблицы для хранения транзакций, если она еще не существует
        _initialization = _database.CreateTableAsync<Transaction>();
    }

    // Метод для добавления новой транзакции в базу данных
    public async Task<int> AddAsync(Transaction transaction)
    {
        // Убедиться, что таблица создана перед добавлением данных
        await _initialization; 
        // Вставка новой транзакции в таблицу
        return await _database.InsertAsync(transaction); 
    }

    // Метод для получения всех транзакций из базы данных
    public async Task<List<Transaction>> GetAllAsync()
    {
        // Убедиться, что таблица создана перед получением данных
        await _initialization;

        // Получение всех транзакций из таблицы и сортировка по дате в порядке убывания
        return await _database
            .Table<Transaction>()
            .OrderByDescending(t => t.Date)
            .ToListAsync();
    }

    // Метод для обновления существующей транзакции в базе данных
    public async Task<int> UpdateSync(Transaction transaction)
    {
        // Убедиться, что таблица создана перед обновлением данных
        await _initialization;
        // Обновление транзакции в таблице
        return await _database.UpdateAsync(transaction);
    }

    // Метод для удаления транзакции из базы данных
    public async Task<int> DeleteSync(Transaction transaction)
    {
        // Убедиться, что таблица создана перед удалением данных
        await _initialization;
        // Удаление транзакции из таблицы
        return await _database.DeleteAsync(transaction); 
    }
}