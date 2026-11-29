export const VK_COMMUNITY_URL = "https://vk.ru/remont_pk_puhkino";

const VK_COMMUNITY_ID = "174589022";
const VK_WIDGET_HEIGHT = "1000";

export const createVkCommunityWidgetUrl = (pageUrl: string) => {
  const widgetUrl = new URL("https://vk.ru/widget_community.php");
  widgetUrl.search = new URLSearchParams({
    app: "0",
    width: "100%",
    _ver: "1",
    gid: VK_COMMUNITY_ID,
    mode: "4",
    height: VK_WIDGET_HEIGHT,
    url: pageUrl,
  }).toString();
  return widgetUrl.toString();
};
