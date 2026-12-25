package ru.utp.webuchet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class HelpEntry(val name: String, val explanation: String)
private data class HelpSection(val title: String, val entries: List<HelpEntry>)

private val HelpSections = listOf(
    HelpSection(
        title = "Обзор",
        entries = listOf(
            HelpEntry("Клиент", "Создаёт карточку с именем, основным телефоном, сайтом и адресом. В раскрытой карточке можно добавить дополнительные ФИО и номера; звонок открывает системный номеронабиратель. Доступ REG.RU добавляется отдельно."),
            HelpEntry("Контакты", "При выборе контакта открывается системное окно Android. Приложение получает только выбранный номер, а не всю адресную книгу."),
            HelpEntry("Напоминание", "Добавляет отдельное действие к проекту и не заменяет его основной план."),
            HelpEntry("Новый проект", "Создаёт проект для выбранного клиента или новую карточку клиента вместе с проектом. Номер телефона помогает связать последующие проекты с той же карточкой."),
            HelpEntry("Шаблон проекта", "Выбранный шаблон автоматически добавляет этапы в чек-лист. Их можно изменить в карточке проекта."),
            HelpEntry("Дела и сроки", "Показывают просроченные и ближайшие дела. Нажатие на запись открывает связанный проект."),
            HelpEntry("Деньги по месяцам", "Отделяет записанные оплаты и расходы от ожидаемых остатков и продлений. Плановые суммы не гарантируют поступление."),
            HelpEntry("Воронка клиентов", "Показывает этапы работы с клиентом. Этапы хранятся на телефоне и не синхронизируются с сайтом."),
            HelpEntry("Виджет «Быстрый старт»", "Кнопки на домашнем экране открывают формы клиента и напоминания; данные клиентов в виджете не показываются."),
        ),
    ),
    HelpSection(
        title = "Клиент и проект",
        entries = listOf(
            HelpEntry("Быстрые действия", "Звонок и сообщение открывают системные приложения; действие вы подтверждаете там. Адрес можно открыть на карте или скопировать."),
            HelpEntry("Доступ REG.RU", "Логин и пароль шифруются ключом Android Keystore. Для удаления очистите оба поля и сохраните. Данные попадут только в полную зашифрованную копию .wubak и не передаются при синхронизации карточек с сайтом."),
            HelpEntry("План проекта", "Срок, ближайшее действие, напоминание и план часов. Напоминания о сроке приходят за 7 дней, за день и в день срока; Android может ограничить уведомления."),
            HelpEntry("Задачи", "Чек-лист можно заполнить вручную или создать из шаблона при добавлении проекта."),
            HelpEntry("История общения", "Сохраняет итоги разговоров, договорённости и следующий шаг с напоминанием."),
            HelpEntry("Продления услуг", "Учитывает даты и ориентировочные суммы. Напоминания приходят за 30, 14, 7 и 1 день, а также в день продления. После отметки «Продлил» следующий срок сдвигается на заданный период."),
            HelpEntry("Смета PDF", "Это информационный документ, не кассовый чек и не налоговый документ. Android откроет меню отправки; файл отправится после вашего выбора. Этап меняется отдельно."),
            HelpEntry("Оплаты и расходы", "Оплаты — записанные платежи. Плановая прибыль считается как стоимость проекта минус записанные расходы; налоги и ваше время не учитываются. PDF-чек хранится на этом телефоне и входит в полную резервную копию."),
            HelpEntry("Оплата по ссылке — макет", "В карточке проекта можно посмотреть пример будущей страницы оплаты. Пока сервис не подключён: настоящая ссылка не создаётся, данные не отправляются, автоматический чек НПД не оформляется. Фактические оплаты по-прежнему записываются вручную."),
            HelpEntry("Учёт времени", "Таймер записывает рабочие сессии; одновременно активен один проект. Ориентир стоимости часа — стоимость проекта, разделённая на отмеченное время, а не прибыль или налоговый расчёт."),
            HelpEntry("Сайт и SSL", "Проверка включается отдельно в активном проекте и выполняется на телефоне примерно раз в сутки при наличии сети. Используется обычная проверка сертификата; адрес не отправляется стороннему мониторингу. Android может отложить проверку."),
            HelpEntry("Проверка из регионов", "Ручная проверка из выбранных VPS-точек требует отдельного первого согласия. Отправляется только origin сайта и выбранные страны; путь и параметры адреса не передаются. Результаты не сохраняются в истории приложения. Если точки ещё не настроены, реальных региональных результатов не будет."),
            HelpEntry("Заметки голосом", "Речь распознаёт выбранная системная служба Android. Обработка аудио зависит от её настроек конфиденциальности."),
            HelpEntry("Ссылки и файлы", "Ссылки открываются в браузере. PDF и фото хранятся в закрытой папке приложения и входят в полную резервную копию."),
        ),
    ),
    HelpSection(
        title = "Копии и синхронизация",
        entries = listOf(
            HelpEntry("Переносная копия .wubak", "Содержит данные и файлы проекта в зашифрованном виде. Парольную фразу храните отдельно: без неё файл не восстановить."),
            HelpEntry("Восстановление", "Заменяет данные на телефоне, а не объединяет их. Сначала сохраните копию записей, которые хотите оставить."),
            HelpEntry("Копия на OneDash", "Это полная резервная копия клиентов, проектов и файлов: архив шифруется на телефоне, сервер получает только шифротекст. Парольная фраза остаётся на телефоне. Фоновая отправка использует Wi‑Fi, ручная — любое соединение. Выключение не удаляет старые копии."),
            HelpEntry("Синхронизация с сайтом", "Передаёт ограниченный набор карточек клиентов и основных полей проектов. Пароли, оплаты, расходы, чеки, вложения, история общения и задачи не передаются. Первая отправка требует согласия; конфликты показываются для выбора."),
            HelpEntry("Подключение сайта", "Создайте одноразовый код в «Личный инструмент → Жизнь самурая → Клиенты и проекты» на сайте и введите его на телефоне."),
            HelpEntry("Обновление приложения", "Нужен полный аккаунт администратора сайта. Пароль не сохраняется; токен хранится зашифрованным на телефоне. Проверка выполняется при запуске или вручную; APK сверяется по SHA-256, а установку подтверждают в Android. Для обновления поверх старой версии подпись APK должна совпадать. Не удаляйте приложение, пока не проверили резервную копию и парольную фразу."),
        ),
    ),
    HelpSection(
        title = "Защита и оформление",
        entries = listOf(
            HelpEntry("ПИН-код и биометрия", "ПИН-код — 4–8 цифр; не выбирайте простой код. Биометрия использует системное окно Android. Автоблокировка срабатывает по выбранному интервалу; после полного закрытия приложения код запрашивается снова. Забытый ПИН-код восстановить нельзя."),
            HelpEntry("Шифрование", "Локальная база зашифрована. Доступы REG.RU защищены отдельно и сохраняются в .wubak только внутри зашифрованного архива. PDF и фото находятся в закрытой папке приложения, но не шифруются базой; в .wubak они также зашифрованы."),
        ) + SamuraiSkin.entries.map { HelpEntry(it.title, it.description) },
    ),
)

@Composable
internal fun HelpScreen(onBack: () -> Unit) {
    var expandedSection by rememberSaveable { mutableStateOf<String?>(null) }
    val palette = SamuraiThemeRuntime.palette

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = onBack) { Text("←  Назад") }
        WorkspaceSectionHeading("Справка", "Коротко о возможностях приложения")

        HelpSections.forEach { section ->
            val expanded = expandedSection == section.title
            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    expandedSection = if (expanded) null else section.title
                },
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(section.title, color = palette.ink, fontWeight = FontWeight.SemiBold)
                        Text(if (expanded) "−" else "+", color = palette.primary, fontWeight = FontWeight.Bold)
                    }
                    if (expanded) {
                        section.entries.forEach { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(entry.name, color = palette.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(entry.explanation, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
