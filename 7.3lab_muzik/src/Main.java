import javax.sound.sampled.*;
import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.player.Player;
import java.io.*;
import java.net.*;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.util.concurrent.*;

public class ParallelDownloadAndPlay {

    public static void main(String[] args) {
        System.out.println("=== ПАРАЛЛЕЛЬНОЕ СКАЧИВАНИЕ И ВОСПРОИЗВЕДЕНИЕ MP3 ===\n");

        // Читаем конфигурационный файл
        String configFile = "download_config.txt";

        try {
            // Читаем строки из файла
            String[] lines = readConfigFile(configFile);

            if (lines.length < 2) {
                System.out.println("Ошибка: в файле должно быть минимум 2 строки");
                return;
            }

            // Парсим первую строку (изображение)
            String[] imageConfig = lines[0].split(" ", 2);
            if (imageConfig.length < 2) {
                System.out.println("Ошибка в формате первой строки (изображение)");
                return;
            }
            String imageUrl = imageConfig[0];
            String imageSavePath = imageConfig[1];

            // Парсим вторую строку (mp3 файл)
            String[] audioConfig = lines[1].split(" ", 2);
            if (audioConfig.length < 2) {
                System.out.println("Ошибка в формате второй строки (mp3 файл)");
                return;
            }
            String audioUrl = audioConfig[0];
            String audioSavePath = audioConfig[1];

            System.out.println("Конфигурация загрузки:");
            System.out.println("Изображение: " + imageUrl);
            System.out.println("  Сохранить в: " + imageSavePath);
            System.out.println("Аудио: " + audioUrl);
            System.out.println("  Сохранить в: " + audioSavePath);
            System.out.println();

            // Используем ExecutorService для параллельного выполнения
            ExecutorService executor = Executors.newFixedThreadPool(2);

            // Запускаем загрузку изображения
            Future<Boolean> imageDownload = executor.submit(() -> {
                try {
                    System.out.println("Начало загрузки изображения...");
                    downloadFile(imageUrl, imageSavePath);
                    System.out.println("✓ Изображение успешно загружено и сохранено: " + imageSavePath);
                    return true;
                } catch (Exception e) {
                    System.err.println("✗ Ошибка при загрузке изображения: " + e.getMessage());
                    return false;
                }
            });

            // Запускаем загрузку аудио файла
            Future<Boolean> audioDownload = executor.submit(() -> {
                try {
                    System.out.println("Начало загрузки аудио файла...");
                    downloadFile(audioUrl, audioSavePath);
                    System.out.println("✓ Аудио файл успешно загружен и сохранен: " + audioSavePath);
                    return true;
                } catch (Exception e) {
                    System.err.println("✗ Ошибка при загрузке аудио файла: " + e.getMessage());
                    return false;
                }
            });

            // Ожидаем завершения загрузок
            try {
                boolean imageSuccess = imageDownload.get();
                boolean audioSuccess = audioDownload.get();

                if (imageSuccess && audioSuccess) {
                    System.out.println("\n✓ Все файлы успешно загружены!");

                    // Воспроизводим mp3 файл
                    System.out.println("\nНачинаю воспроизведение аудио файла...");
                    playMP3File(audioSavePath);

                } else {
                    System.out.println("\n⚠ Загрузка завершена с ошибками.");
                    if (!imageSuccess) {
                        System.out.println("  - Изображение не загружено");
                    }
                    if (!audioSuccess) {
                        System.out.println("  - Аудио файл не загружен");
                    }
                }

            } catch (InterruptedException e) {
                System.err.println("Загрузка была прервана: " + e.getMessage());
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                System.err.println("Ошибка выполнения: " + e.getMessage());
            }

            // Завершаем executor
            executor.shutdown();

        } catch (FileNotFoundException e) {
            System.err.println("Файл конфигурации не найден: " + configFile);
            System.err.println("Создайте файл " + configFile + " со следующим содержанием:");
            System.err.println("<ссылка_на_изображение> <путь_для_сохранения_изображения>");
            System.err.println("<ссылка_на_mp3> <путь_для_сохранения_mp3>");
        } catch (IOException e) {
            System.err.println("Ошибка чтения файла конфигурации: " + e.getMessage());
        }
    }

    /**
     * Чтение конфигурационного файла
     */
    private static String[] readConfigFile(String filename) throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(filename));
        String line;
        StringBuilder content = new StringBuilder();

        while ((line = reader.readLine()) != null) {
            if (!line.trim().isEmpty()) {
                content.append(line).append("\n");
            }
        }
        reader.close();

        return content.toString().split("\n");
    }

    /**
     * Загрузка файла по URL с использованием NIO
     */
    private static void downloadFile(String fileUrl, String savePath) throws IOException {
        URL url = new URL(fileUrl);

        // Создаем директорию для сохранения, если она не существует
        File saveFile = new File(savePath);
        File parentDir = saveFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        // Используем NIO для эффективной загрузки
        try (ReadableByteChannel byteChannel = Channels.newChannel(url.openStream());
             FileOutputStream fileOutputStream = new FileOutputStream(savePath)) {

            fileOutputStream.getChannel().transferFrom(byteChannel, 0, Long.MAX_VALUE);
        }

        // Проверяем, что файл был загружен
        File downloadedFile = new File(savePath);
        if (downloadedFile.exists() && downloadedFile.length() > 0) {
            System.out.println("  Размер загруженного файла: " + formatFileSize(downloadedFile.length()));
        } else {
            throw new IOException("Файл не был загружен или пуст");
        }
    }

    /**
     * Воспроизведение MP3 файла с использованием javazoom
     */
    private static void playMP3File(String filePath) {
        try {
            FileInputStream fileInputStream = new FileInputStream(filePath);
            BufferedInputStream bufferedInputStream = new BufferedInputStream(fileInputStream);

            // Создаем плеер
            Player player = new Player(bufferedInputStream);

            // Запускаем воспроизведение в отдельном потоке
            Thread playThread = new Thread(() -> {
                try {
                    System.out.println("Воспроизведение аудио файла...");
                    System.out.println("Для остановки нажмите Ctrl+C");
                    player.play();

                    if (player.isComplete()) {
                        System.out.println("\n✓ Воспроизведение завершено");
                    }
                } catch (JavaLayerException e) {
                    System.err.println("Ошибка воспроизведения: " + e.getMessage());
                }
            });

            playThread.start();

            // Даем пользователю возможность остановить воспроизведение
            System.out.println("Нажмите Enter для остановки воспроизведения...");
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
            reader.readLine();

            // Останавливаем воспроизведение
            player.close();
            System.out.println("Воспроизведение остановлено.");

        } catch (FileNotFoundException e) {
            System.err.println("Файл не найден: " + filePath);
        } catch (JavaLayerException e) {
            System.err.println("Ошибка при воспроизведении MP3: " + e.getMessage());
            System.err.println("Убедитесь, что библиотека javazoom добавлена в зависимости проекта");
        } catch (IOException e) {
            System.err.println("Ошибка ввода-вывода: " + e.getMessage());
        }
    }

    /**
     * Вспомогательный метод для форматирования размера файла
     */
    private static String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " Б";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.2f КБ", bytes / 1024.0);
        } else if (bytes < 1024 * 1024 * 1024) {
            return String.format("%.2f МБ", bytes / (1024.0 * 1024.0));
        } else {
            return String.format("%.2f ГБ", bytes / (1024.0 * 1024.0 * 1024.0));
        }
    }
}