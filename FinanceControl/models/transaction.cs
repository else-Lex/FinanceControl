using System; // Подключение пространства имен System для использования базовых классов .NET
using System.Collections.Generic; // Подключение пространства имен System.Collections.Generic для использования коллекций, таких как List
using System.Text; // Подключение пространства имен System для использования базовых классов .NET
using SQLite; // Подключение пространства имен SQLite для работы с базой данных SQLite

namespace FinanceControl.models;

// <summary>
[Table("transaction")]
// Класс, представляющий транзакцию в финансовом приложении
public class Transaction
{
    // Первичный ключ для идентификации транзакции, с автоинкрементом
    [PrimaryKey, AutoIncrement]
    // Свойство для хранения уникального идентификатора транзакции
    public int Id { get; set; }
    // Свойство для хранения суммы транзакции
    public long Amount { get; set; }
    // Свойство для хранения описания транзакции
    public string Description { get; set; } = String.Empty;
    // Свойство для хранения даты транзакции
    public DateTime Date { get; set; } = DateTime.Now;
}