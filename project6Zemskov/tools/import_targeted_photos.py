import json
from html.parser import HTMLParser
from urllib.parse import urljoin, urlparse
from urllib.request import Request, urlopen
from collections import defaultdict
import import_unwrapped_web_photos as importer

PAGES = [
    ("vatrushka", "jam_iamcook", "https://www.iamcook.ru/showrecipe/8661", "Ватрушки с клубничным вареньем"),
    ("vatrushka", "raspberry_iamcook", "https://www.iamcook.ru/showrecipe/40520", "Ватрушки с малиновым вареньем"),
    ("vatrushka", "apricot_vkusnyashka", "https://vkusnyashka.org/torty_vypechka/116/", "Ватрушки с абрикосовым вареньем"),
    ("vatrushka", "apple_gastronom", "https://www.gastronom.ru/recipe/61013/vatrushki-s-povidlom", "Ватрушки с повидлом"),
    ("vatrushka", "berries_gastronom", "https://www.gastronom.ru/recipe/24053/vatrushki-s-jagodami", "Ватрушки с ягодами"),
    ("vatrushka", "raspberry_gastronom", "https://www.gastronom.ru/recipe/66749/vatrushki-s-malinoj", "Ватрушки с малиной"),
    ("vatrushka", "jam_foodru", "https://food.ru/recipes/50297-vatrushki-s-varenem", "Ватрушки с вареньем"),
    ("vatrushka", "jam_lifehacker", "https://lifehacker.ru/recipe/vatrushki-s-povidlom/", "Ватрушки с повидлом"),
    ("vatrushka", "jam_knife", "https://knife-shishulin.ru/vatryshki-s-povidlom", "Ватрушки с повидлом"),
    ("vatrushka", "jam_tvcook", "https://www.tvcook.ru/old/recipes/vipechka/pirozhki/vatrushki-s-povidlom.html", "Ватрушки с повидлом"),
    ("kalach", "sesame_povar", "https://povar.ru/recipes/kalach-64427.html", "Плетёный калач с кунжутом"),
    ("kalach", "christmas_russianfood", "https://www.russianfood.com/recipes/recipe.php?rid=160435", "Рождественский калач с маком и изюмом"),
    ("kalach", "northern_bakinskiy", "https://bakinskiybulvar.ru/kalaciki/", "Северные плетёные калачи"),
    ("kalach", "omsk_gotovim", "https://www.gotovim.ru/recepts/bake/kalach/41066.shtml", "Омские плетёные калачи"),
    ("kalach", "sesame_tutknow", "https://tutknow.com/cookery/baking/17655-pletenye-bulochki-s-kunzhutom-v-duhovke.html", "Плетёные мини-калачи с кунжутом"),
    ("pretzel", "gastronom_19060", "https://www.gastronom.ru/recipe/19060/breceli", "Брецели"),
    ("pretzel", "gastronom_38632", "https://www.gastronom.ru/recipe/38632/brecel", "Брецель"),
    ("pretzel", "openkitchen_salt", "https://openkitchen.eda.yandex/article/dishes/recipes/bretseli-s-solyu", "Брецели с солью"),
    ("pretzel", "grandkulinar_soft", "https://grandkulinar.ru/16325-myagkie-solenye-breceli.html", "Мягкие солёные брецели"),
    ("pretzel", "gring", "https://g-ring.ru/brecel.html", "Брецель"),
    ("pirozhok", "cherry_pechenuka", "https://pechenuka.ru/news/duxovye-pirozhki-s-vishnej-recept/", "Закрытые духовые пирожки с вишней"),
    ("pirozhok", "cherry_hotchocolate", "https://hot-chocolate.ru/recipes/pechyonye-pirozhki-s-vishnej/", "Печёные пирожки с вишней"),
    ("pirozhok", "cherry_gastronom", "https://www.gastronom.ru/recipe/4544/pirozhki-s-vishnyami", "Пирожки с вишней"),
]

class Metadata(HTMLParser):
    def __init__(self):
        super().__init__()
        self.images = {}
    def handle_starttag(self, tag, attrs):
        if tag != "meta":
            return
        attrs = dict(attrs)
        key = attrs.get("property", attrs.get("name", "")).lower()
        if key in ("og:image:secure_url", "og:image", "twitter:image") and attrs.get("content"):
            self.images.setdefault(key, attrs["content"])

def main():
    rows = json.loads(importer.MANIFEST_PATH.read_text(encoding="utf-8"))
    present = {row["id"] for row in rows}
    sources, failures = [], []
    for category, slug, page, title in PAGES:
        identifier = "targeted_" + category + "_" + slug
        if identifier in present:
            continue
        try:
            request = Request(page, headers={"User-Agent": importer.USER_AGENT, "Accept": "text/html"})
            with urlopen(request, timeout=20) as response:
                if urlparse(response.geturl()).scheme != "https":
                    raise ValueError("non-HTTPS page")
                html = response.read(3_000_000).decode("utf-8", errors="replace")
            parser = Metadata()
            parser.feed(html)
            image = next((parser.images[k] for k in ("og:image:secure_url", "og:image", "twitter:image") if k in parser.images), None)
            if not image:
                raise ValueError("no main image metadata")
            image = urljoin(page, image)
            if urlparse(image).scheme != "https":
                raise ValueError("non-HTTPS image")
            sources.append(dict(id=identifier, class_id=category, title=title, url=image, page=page,
                                author=urlparse(page).hostname, group="targeted-" + slug,
                                note="Finished product recipe page; main image selected from page metadata; visual review still required.",
                                metadata_only=True))
        except Exception as exc:
            failures.append(dict(page=page, error=str(exc)))
    importer.SOURCES = sources
    if sources:
        importer.main()
    (importer.DATASET / "targeted_source_discovery.json").write_text(json.dumps(
        {"candidate_pages": len(PAGES), "resolved": len(sources), "already_present": sum(
            "targeted_" + category + "_" + slug in present for category, slug, _, _ in PAGES),
         "failed": failures}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

if __name__ == "__main__":
    main()
