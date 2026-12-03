using Project5Zemskov.UI;

namespace Project5Zemskov;

internal static class Program
{
    [STAThread]
    private static void Main()
    {
        ApplicationConfiguration.Initialize();
        using var instance = new Mutex(true, "Local\\Project5Zemskov", out bool firstInstance);
        if (!firstInstance)
        {
            MessageBox.Show("Приложение уже запущено.", "Практическая работа №5");
            return;
        }

        try
        {
            Application.Run(new EditorForm());
        }
        catch (Exception ex)
        {
            MessageBox.Show(ex.Message, "Ошибка запуска", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
        finally
        {
            instance.ReleaseMutex();
        }
    }
}
