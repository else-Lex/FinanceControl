// Подключение необходимых пространств имен для работы с MAUI и логированием
using Microsoft.Extensions.Logging;
// Подключение пространства имен FinanceControl.data для использования класса FinanceDatabase
using FinanceControl.data;
// Подключение пространства имен FinanceControl.ViewModels для использования класса MainViewModel
using FinanceControl.ViewModels;

namespace FinanceControl.Services
{
    // Класс MauiProgram, который отвечает за создание и настройку приложения MAUI
    public static class MauiProgram
    {
        // Метод для создания и настройки приложения MAUI
        public static MauiApp CreateMauiApp()
        {
            // Создание билдера приложения MAUI
            var builder = MauiApp.CreateBuilder(); 
            builder
                .UseMauiApp<App>()
                .ConfigureFonts(fonts =>
                {
                    fonts.AddFont("OpenSans-Regular.ttf", "OpenSansRegular");
                    fonts.AddFont("OpenSans-Semibold.ttf", "OpenSansSemibold");
                });
#if DEBUG
            // Добавление отладочного логирования в режиме отладки
            builder.Logging.AddDebug();
#endif
            // Создание одного экземпляра базы данных для всего приложения
            builder.Services.AddSingleton<FinanceDatabase>();
            // Регистрация MainViewModel как транзиентного сервиса, чтобы каждый раз при запросе создавался новый экземпляр
            builder.Services.AddTransient<MainViewModel>();
            // Регистрация сервисов для работы с транзакциями и категориями
            return builder.Build();
        }
    }
}
