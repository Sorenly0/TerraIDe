import json
from html.parser import HTMLParser
from urllib.parse import urljoin, urlparse
from urllib.request import Request, urlopen
from collections import defaultdict
import import_unwrapped_web_photos as importer

PAGES = [
    ("baton", "lesaffre", "https://lesaffre.ru/baking-centertm/retsepturyi/baton/", "Батон нарезной"),
    ("baton", "praktiki", "https://kulinarnyepraktiki.com/baton-nareznoj/", "Батон нарезной"),
    ("baton", "lesaffre_opara", "https://lesaffre.ru/baking-centertm/retsepturyi/baton-oparnyi/", "Батон нарезной"),
    ("baton", "swageda_gost", "https://swageda.ru/domashniy-hleb/baton-nareznoy-po-gostu", "Батон нарезной"),
    ("baton", "edim120100", "https://www.edimdoma.ru/retsepty/120100-nareznoy-baton", "Батон нарезной"),
    ("baton", "edim48442", "https://www.edimdoma.ru/retsepty/48442-baton-nareznoy-gost", "Батон нарезной"),
    ("baton", "saechka4478", "https://www.saechka.ru/recipes/recipe_4478", "Батон нарезной"),
    ("baton", "yummybook", "https://yummybook.ru/recept/domashnij-baton-nareznoj", "Батон нарезной"),
    ("darnitsky", "swageda_zakvaska", "https://swageda.ru/domashniy-hleb/darnickiy-hleb-na-zakvaske", "Дарницкий хлеб"),
    ("darnitsky", "povar85635", "https://m.povar.ru/recipes/darnickii_hleb_na_zakvaske-85635.html", "Дарницкий хлеб"),
    ("darnitsky", "dacha", "https://dacha.com.ru/darnickii-hleb-na-zakvaske/", "Дарницкий хлеб"),
    ("darnitsky", "iam35262", "https://www.iamcook.ru/showrecipe/35262", "Дарницкий хлеб"),
    ("darnitsky", "finecooking", "https://finecooking.ru/recipe/darnickij-hleb-na-zakvaske", "Дарницкий хлеб"),
    ("borodinsky", "bork", "https://www.bork.ru/recipes/khleb-borodinskiy/", "Бородинский хлеб"),
    ("saika", "edim137109", "https://www.edimdoma.ru/retsepty/137109-sayki", "Сайки"),
    ("saika", "iam10001", "https://www.iamcook.ru/showrecipe/10001", "Сайка"),
    ("ciabatta", "edim36191", "https://www.edimdoma.ru/retsepty/36191-chiabatta", "Чиабатта"),
    ("ciabatta", "edim33840", "https://www.edimdoma.ru/retsepty/33840-chiabatta", "Чиабатта"),
    ("sushka", "povar64636", "https://povar.ru/recipes/sushki_domashnie-64636.html", "Сушки домашние"),
    ("sushka", "edim17776", "https://www.edimdoma.ru/retsepty/17776-sushki-domashnie", "Сушки домашние"),
    ("sushka", "edim78918", "https://www.edimdoma.ru/retsepty/78918-sushki-na-sguschennom-moloke", "Сушки с маком"),
    ("bublik", "edim86461", "https://www.edimdoma.ru/retsepty/86461-bubliki", "Бублики"),
    ("bublik", "edim4311", "https://www.edimdoma.ru/retsepty/4311-bubliki", "Бублики"),
    ("bublik", "swageda", "https://swageda.ru/bulochki/bubliki-v-domashnih-usloviyah", "Бублики"),
    ("kalach", "edim44319", "https://www.edimdoma.ru/retsepty/44319-kalach-pletenyy", "Калач плетёный"),
    ("vatrushka", "edim117166", "https://www.edimdoma.ru/retsepty/117166-vatrushki-iz-drozhzhevogo-testa-s-vareniem", "Ватрушки с вареньем"),
    ("vatrushka", "povar89714", "https://povar.ru/recipes/vatrushki_s_tvorogom_i_varenem-89714.html", "Ватрушки с творогом и вареньем"),
    ("vatrushka", "edim145646", "https://www.edimdoma.ru/retsepty/145646-vatrushki", "Ватрушки с кремом"),
    ("ciabatta", "gastronom31465", "https://www.gastronom.ru/recipe/31465/chiabatta", "Чиабатта"),
    ("ciabatta", "iamcook1272", "https://www.iamcook.ru/showrecipe/1272", "Чиабатта"),
    ("darnitsky", "stranamasterov310053", "https://stranamasterov.ru/node/310053", "Хлеб Дарницкий"),
    ("darnitsky", "bork", "https://www.bork.ru/recipes/khleb-darnitskiy/", "Хлеб Дарницкий"),
    ("borodinsky", "gotovim", "https://www.gotovim.ru/sbs/hleborodinskiy.shtml", "Хлеб бородинский"),
    ("borodinsky", "swageda_gost", "https://swageda.ru/domashniy-hleb/borodinskiy-hleb-po-gost-2077-84", "Бородинский хлеб по ГОСТ"),
    ("vatrushka", "swageda_varenem", "https://swageda.ru/pirozhki/vatrushki-s-varenem", "Ватрушки с вареньем"),
    ("vatrushka", "jam_arecooking", "https://arecooking.ru/vypechka/bulochki/vatrushki-s-povidlom", "Ватрушки с повидлом"),
    ("vatrushka", "jam_swageda", "https://swageda.ru/pirozhki/vatrushki-s-povidlom", "Ватрушки с повидлом"),
    ("vatrushka", "jam_iamcook5905", "https://www.iamcook.ru/showrecipe/5905", "Ватрушки с повидлом"),
    ("vatrushka", "jam_ovkuse4169793", "https://ovkuse.ru/recipes/4169793", "Ватрушки школьные с яблочным повидлом"),
    ("vatrushka", "jam_rva", "https://rv-a.ru/vatryshki-s-povidlom.html", "Ватрушки с повидлом"),
    ("kalach", "braid_gastronom43240", "https://www.gastronom.ru/recipe/43240/sdobnyj-pletenyj-kalach", "Сдобный плетёный калач"),
    ("saika", "swageda", "https://swageda.ru/domashniy-hleb/sayka", "Сайка"),
    ("darnitsky", "iamcook3976", "https://www.iamcook.ru/showrecipe/3976", "Дарницкий хлеб"),
    ("plushka", "saechka", "https://www.saechka.ru/recipes/recipe_plyushka_moskovskaya", "Плюшка Московская"),
    ("plushka", "academy", "https://baking-academy.ru/keks-i-bulochki/plyushka-moskovkaya/", "Плюшка Московская"),
    ("plushka", "academy2", "https://baking-academy.ru/keks-i-bulochki/moskovskaya-plyushka/", "Московская плюшка"),
    ("plushka", "ovkuse11199774", "https://ovkuse.ru/recipes/11199774", "Плюшка Московская"),
    ("plushka", "ovkuse14034620", "https://ovkuse.ru/recipes/14034620", "Плюшка Московская"),
    ("plushka", "ovkuse15959112", "https://ovkuse.ru/recipes/15959112", "Плюшка Московская"),
    ("plushka", "azbyka", "https://azbyka.ru/recept/moskovskaya-plyushka/", "Московская плюшка"),
    ("plushka", "delovcusa", "https://delo-vcusa.ru/recept/plyushka-moskovskaya/", "Плюшка Московская"),
    ("plushka", "mpovar", "https://mpovar.ru/pljushka-moskovskaja.html", "Плюшка Московская"),
    ("poppy", "vkusnyblog", "https://www.vkusnyblog.com/recipe/bulochki-s-makom/", "Булочки с маком"),
    ("poppy", "gastronom50554", "https://www.gastronom.ru/recipe/50554/bulochki-s-makom", "Булочки с маком"),
    ("poppy", "iamcook5735", "https://www.iamcook.ru/showrecipe/5735", "Маленькие булочки с маком"),
    ("poppy", "iamcook5876", "https://www.iamcook.ru/showrecipe/5876", "Булочки с маком"),
    ("poppy", "kedem", "https://www.kedem.ru/recipe/pasha/bulochki-s-makom/", "Булочки с маком"),
    ("poppy", "pechenuka", "https://pechenuka.ru/news/bulochki-s-makom-recept/", "Булочки с маком"),
    ("poppy", "academy", "https://baking-academy.ru/bulochki/bulochka-s-makom-_11248/", "Булочка с маком"),
    ("borodinsky", "swageda", "https://swageda.ru/domashniy-hleb/klassicheskiy-domashniy-borodinskiy-hleb-v-duhovke", "Бородинский хлеб"),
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
    existing_pages = {row.get("source") for row in rows if row.get("image")}
    sources, failures = [], []
    for category, slug, page, title in PAGES:
        identifier = "targeted_" + category + "_" + slug
        if identifier in present or page in existing_pages:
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
