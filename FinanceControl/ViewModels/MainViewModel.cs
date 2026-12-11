// <summary>
using System;
// Подключение пространства имен System.Collections.Generic для использования коллекций, таких как List
using System.Collections.Generic;
// Подключение пространства имен System.Text для использования базовых классов .NET
using System.Text;
// Подключение пространства имен CommunityToolkit.Mvvm.ComponentModel для использования атрибутов и базовых классов MVVM
using CommunityToolkit.Mvvm.ComponentModel;
// Подключение пространства имен CommunityToolkit.Mvvm.Input для использования команд MVVM
using CommunityToolkit.Mvvm.Input;
// Подключение пространства имен FinanceControl.data для использования класса FinanceDatabase
using FinanceControl.data;
// Подключение пространства имен FinanceControl.models для использования класса Transaction
using FinanceControl.models;
// Подключение пространства имен System.Collections.ObjectModel для использования ObservableCollection
using System.Collections.ObjectModel;

namespace FinanceControl.ViewModels
{
    public partial class MainViewModel : ObservableObject
    {
        // Объект базы данных для работы с транзакциями
        private readonly FinanceDatabase _database;

        // Конструктор класса MainViewModel, который принимает объект базы данных и инициализирует его
        public MainViewModel(FinanceDatabase database)
        {
            // Инициализация объекта базы данных
            _database = database;
        }

        // Метод для загрузки всех транзакций из базы данных
        public ObservableCollection<Transaction> Transactions { get; } = new();

        [RelayCommand]
        private async Task LoadTransactionsAsync()
        {
            // Получение всех транзакций из базы данных
            var transactions = await _database.GetAllAsync();
            // Очистка текущей коллекции транзакций
            Transactions.Clear();
            // Добавление полученных транзакций в коллекцию
            foreach (var transaction in transactions)
            {
                Transactions.Add(transaction);
            }
        }
    }
}
