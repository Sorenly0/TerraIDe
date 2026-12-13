"""Import manually reviewed unwrapped bakery photos for the private classroom demo."""
from collections import Counter, defaultdict
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST_PATH = DATASET / "manifest.json"
SOURCE_REPORT = DATASET / "private_classroom_sources.json"
REPORT_PATH = DATASET / "web_photo_import_report.json"
MAX_BYTES = 24 * 1024 * 1024
MAX_EDGE = 640
USER_AGENT = "Mozilla/5.0 (compatible; TerraIDe-Bakery-Dataset/1.1)"
RIGHTS_NOTE = (
    "Copyright remains with the respective publisher or uploader. Kept only in the "
    "user's private, non-commercial classroom project; no public redistribution."
)
RIGHTS_STATUS = "Rights not verified; private non-commercial classroom demo only"

SOURCES = [
    # Darnitsky rye-wheat bread.
    {"id":"web_darnitsky_garlyn","class_id":"darnitsky","title":"Дарницкий хлеб — готовая буханка","url":"https://s3.garlyn.ru/recipe-images/5efac40a-aa3d-48d9-8bde-846764ef9d62/a1399e0d-9070-4a14-a83e-f3904db9e295.jpg","page":"https://garlyn.ru/recipes/116","author":"Garlyn; photographer not stated","group":"garlyn-darnitsky","note":"Finished Darnitsky loaf; no retail packaging visible."},
    {"id":"web_darnitsky_svizhe","class_id":"darnitsky","title":"Дарницкий хлеб 500 г","url":"https://svizhe.com.ua/erpadmin/img/product_images/dir_0/dir_1135/1.jpg","page":"https://svizhe.com.ua/darnitskiy-hlb-500gr/p1135/","author":"Svіzhe bakery; photographer not stated","group":"svizhe-darnitsky","note":"Unwrapped Darnitsky loaf on a plain background."},
    {"id":"web_darnitsky_mondaydelights","class_id":"darnitsky","title":"Дарницкий хлеб на закваске","url":"https://mondaydelights.ru/images/recipe/87263_DSC_8026.jpg","page":"https://mondaydelights.ru/retsepty/retsepty_spiskom/darnickiy-hleb-na-zakvaske","author":"Monday Delights; photographer not stated","group":"mondaydelights-darnitsky","note":"Finished rye-wheat loaf from a recipe specifically titled Darnitsky bread."},
    {"id":"web_darnitsky_iamcook","class_id":"darnitsky","title":"Дарницкий хлеб по ГОСТу","url":"https://img.iamcook.ru/2021/upl/recipes/cat/u-bbda1a9ae90463489d64fc76978aecca.jpg","page":"https://www.iamcook.ru/showrecipe/24122","author":"iamcook recipe contributor; name on page","group":"iamcook-darnitsky-24122","note":"Finished Darnitsky loaf and crumb view; no retail package."},
    {"id":"web_darnitsky_gastronom","class_id":"darnitsky","title":"Дарницкий хлеб","url":"https://images.gastronom.ru/ZloeQijzxsI2X4fM1saTc9Da0BUxOIg4B7nF2MwP6Fg/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzIxMDY3MmJjLTgzMjAtNGYyOS04ZDNmLTg1ODVkZGJjMDMxMS5qcGc.webp","page":"https://www.gastronom.ru/recipe/42433/darnickij-hleb","author":"Gastronom editorial; photographer not stated","group":"gastronom-darnitsky-42433","note":"Finished Darnitsky loaf from a recipe page specifically naming the bread."},
    {"id":"web_darnitsky_ovkuse","class_id":"darnitsky","title":"Дарницкий хлеб — домашняя выпечка","url":"https://media.ovkuse.ru/images/step_attachments/ed302aa1-4dfa-4b77-b04d-a233f02bec99/ed302aa1-4dfa-4b77-b04d-a233f02bec99.jpg","page":"https://ovkuse.ru/recipes/16273134","author":"Svetlana.indiana_rp","group":"ovkuse-darnitsky-16273134","note":"Finished Darnitsky loaf from a named recipe; no retail packaging."},
    {"id":"web_darnitsky_magend","class_id":"darnitsky","title":"Дарницкий хлеб — буханка","url":"https://magend.ru/upload/iblock/55c/55c72b091292569625bec2aff9912420.jpg","page":"https://magend.ru/novosti/darnickiy-hleb-istoriya-kirpichika/","author":"Magend; photographer not stated","group":"magend-darnitsky","note":"Finished unwrapped Darnitsky loaf."},
    {"id":"web_darnitsky_natasha_sliced","class_id":"darnitsky","title":"Darnitskiy rye bread — sliced loaf","url":"https://i0.wp.com/natashasbaking.com/wp-content/uploads/2025/04/Darnitskiy_Rye_6739.jpg?ssl=1","page":"https://natashasbaking.com/darnitskiy-rye-bread/","author":"Natalya Syanova","group":"natashasbaking-darnitsky","note":"Finished Darnitsky loaf with visible crumb; no retail packaging."},
    {"id":"web_darnitsky_natasha_pan","class_id":"darnitsky","title":"Darnitskiy rye bread — loaf in baking tin","url":"https://i0.wp.com/natashasbaking.com/wp-content/uploads/2025/04/Darnitskiy_Rye_6717.jpg?ssl=1","page":"https://natashasbaking.com/darnitskiy-rye-bread/","author":"Natalya Syanova","group":"natashasbaking-darnitsky","note":"Finished bread in a baking tin; tin is baking equipment, not retail packaging."},
    {"id":"web_darnitsky_edimdoma","class_id":"darnitsky","title":"Дарницкий хлеб на закваске","url":"https://e3.edimdoma.ru/data/recipes/0014/8766/148766-ed4_big_wide.jpg?1759115941=","page":"https://www.edimdoma.ru/retsepty/148766-darnitskiy-hleb-na-zakvaske","author":"alla_33","group":"edimdoma-darnitsky-148766","note":"Finished Darnitsky bread from a recipe page."},
    {"id":"web_darnitsky_yummybook","class_id":"darnitsky","title":"Хлеб Дарницкий","url":"https://yummybook.ru/cloud/images/recipe/item/9674/image_large_90355f0adbaa36fa794554060_94554061.jpg","page":"https://yummybook.ru/recept/hleb-darnickij","author":"vishenka","group":"yummybook-darnitsky-9674","note":"Finished Darnitsky loaf from a named recipe."},
    {"id":"web_darnitsky_malinika","class_id":"darnitsky","title":"Дарницкий хлеб в домашних условиях","url":"https://malinika.ru/wp-content/uploads/e/b/7/eb7914309d0095d543d5ae5b8c721677.jpeg","page":"https://malinika.ru/darnickij-hleb-v-domasnih-usloviah-3-foto-recepta/","author":"Malinika; contributor name not stated","group":"malinika-darnitsky","note":"Finished homemade Darnitsky loaf, not packaged."},
    {"id":"web_darnitsky_cookcrumb","class_id":"darnitsky","title":"Homemade Darnitsky bread","url":"https://cookcrumb.com/storage/5/27/233650/conversions/medium.jpg","page":"https://www.cookcrumb.com/pastries-and-cakes/6124-homemade-darnitsky-bread","author":"Lucas Halstead","group":"cookcrumb-darnitsky-6124","note":"Finished Darnitsky bread from a recipe page."},
    {"id":"web_darnitsky_finecooking","class_id":"darnitsky","title":"Дарницкий хлеб на закваске — готовый хлеб","url":"https://finecooking.ru/images/recipe/darnickij-hleb-na-zakvaske/step-5fb96bc579423/480w.jpg","page":"https://finecooking.ru/","author":"FineCooking; recipe contributor not stated","group":"finecooking-darnitsky","note":"Finished Darnitsky loaf from a recipe photo gallery."},
    {"id":"web_darnitsky_hozoboz","class_id":"darnitsky","title":"Дарницкий хлеб — готовая буханка","url":"https://hozoboz.com/wp-content/webpc-passthru.php?nocache=1&src=https%3A%2F%2Fhozoboz.com%2Fwp-content%2Fuploads%2F2021%2F04%2F7-11.jpg","page":"https://hozoboz.com/","author":"Hozoboz; contributor not stated","group":"hozoboz-darnitsky","note":"Finished unwrapped Darnitsky bread from recipe content."},

    # Other underrepresented classes.
    {"id":"web_borodinsky_m2","class_id":"borodinsky","title":"Бородинский хлеб — буханка","url":"https://www.m2-shop.ru/img/products_photos/106550231.jpg","page":"https://www.m2-shop.ru/","author":"M2-Shop; photographer not stated","group":"m2-shop-borodinsky","note":"Plain Borodinsky loaf product photo; no package or label visible."},
    {"id":"web_toast_silpo","class_id":"toast","title":"Хлеб тостовый — буханка и ломтики","url":"https://images.silpo.ua/v2/products/744x744/webp/5de66557-88c4-439c-9e92-2f0ecf0719b0.png","page":"https://silpo.ua/","author":"Silpo bakery catalogue","group":"silpo-toast","note":"Unwrapped toast bread loaf and slices on a plain background."},
    {"id":"web_brioche_freshdirect","class_id":"brioche","title":"Brioche loaf","url":"https://www.freshdirect.com/media/images/product/bakery_1/bak_pid_4651290_j.jpg?lastModify=2020-02-10T11%3A52%3A20","page":"https://www.freshdirect.com/","author":"FreshDirect bakery catalogue","group":"freshdirect-brioche","note":"Unwrapped brioche loaf product photo."},

    # Plushka sugar buns.
    {"id":"web_plushka_b2b","class_id":"plushka","title":"Плюшка московская","url":"https://img.b2b.trade/b90483eb-8607-4cd8-a439-3b1610951525/-/preview/-/format/webp/","page":"https://b2b.trade/","author":"B2B.Trade catalogue; photographer not stated","group":"b2b-plushka","note":"Finished sugar bun on a plain surface, no retail packaging."},
    {"id":"web_plushka_ecosever","class_id":"plushka","title":"Плюшки с сахаром","url":"https://www.ecosever.ru/image/preview/article/8/3/6/51836_amp.jpeg","page":"https://www.ecosever.ru/","author":"EcoSever editorial; photographer not stated","group":"ecosever-plushka","note":"Finished sugar buns on a baking surface, not packaged."},
    {"id":"web_plushka_askania","class_id":"plushka","title":"Плюшка московская","url":"https://askania-hлеб.ru/thumb/2/gbr9xZHalbl4IlyXFmdGIQ/r/d/img_1844.png","page":"https://askania-hлеб.ru/","author":"Askania bakery","group":"askania-plushka","note":"Single finished plushka bun, no package."},
    {"id":"web_plushka_gastronom_main","class_id":"plushka","title":"Московская плюшка с сахаром","url":"https://images.gastronom.ru/LPwAuvAq_Rp_JAF0Bkssyv_41oxZuGPRGZNzTQonVmM/pr%3Aarticle-content-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzBiYTc3MmE1LTVjZmMtNDYzMS1hZTcyLTEzNzg2ZDE3MzM2NS5qcGc.webp","page":"https://www.gastronom.ru/text/moskovskaya-plyushka-s-saharom-po-gostu-kak-ona-poyavilas-i-kak-prigotovit-doma-1017428","author":"Gastronom editorial; photographer not stated","group":"gastronom-plushka-1017428","note":"Finished Moscow plushka buns from a dedicated recipe/history article."},
    {"id":"web_plushka_gastronom_plate","class_id":"plushka","title":"Московские плюшки — готовая выпечка","url":"https://images.gastronom.ru/sPSWqsdVD2j50AZZ2i5KSYLtmUTMQ7zmYI2UJoJgNq8/pr%3Aarticle-content-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzliMmRkZTkxLWNkNWEtNGE5MS04ODVlLTIwODNjMzYzYjhmMS5qcGc.webp","page":"https://www.gastronom.ru/text/moskovskaya-plyushka-s-saharom-po-gostu-kak-ona-poyavilas-i-kak-prigotovit-doma-1017428","author":"Gastronom editorial; photographer not stated","group":"gastronom-plushka-1017428","note":"Finished sugar plushka buns, loose on a plate."},
    {"id":"web_plushka_nyamkin","class_id":"plushka","title":"Плюшка сахарная московская","url":"https://nyamkin.ru/images/recepts/medium/5e4f41b8cdab9.jpg","page":"https://nyamkin.ru/","author":"Nyamkin recipe contributor; name not stated","group":"nyamkin-plushka","note":"Finished sugar plushka buns from a named recipe."},
    {"id":"web_plushka_karamelka","class_id":"plushka","title":"Булочка плюшка московская","url":"https://karamelkaeda.ru/wp-content/uploads/2026/02/bulochka-plyushka-moskovskaya-1024x683.jpg","page":"https://karamelkaeda.ru/","author":"Karamelkaeda recipe contributor; name not stated","group":"karamelka-plushka","note":"Finished Moscow plushka buns on a plate."},

    # Vatrushka.
    {"id":"web_vatrushka_babushka","class_id":"vatrushka","title":"Ватрушка с творогом","url":"https://babushkadeli.uk/images/thumbs/0011656_pastry-with-soft-cheese-vatrushka-1-pcs_550.jpeg","page":"https://babushkadeli.uk/","author":"Babushka Deli bakery","group":"babushkadeli-vatrushka","note":"Single finished open-faced vatrushka with cottage-cheese filling."},
    {"id":"web_vatrushka_omsk_cheese","class_id":"vatrushka","title":"Ватрушка с творогом","url":"https://supermarket.tc-omsk.ru/cache/img/stRateably_235x145_0/upload_import_46743.jpg","page":"https://supermarket.tc-omsk.ru/glavnaya-stranitsa/ujutnyy-ugolok","author":"Supermarket TC-Omsk bakery catalogue","group":"tc-omsk-vatrushka","note":"Unwrapped finished vatrushka with cottage-cheese centre."},
    {"id":"web_vatrushka_omsk_jam","class_id":"vatrushka","title":"Ватрушка с ягодной начинкой","url":"https://supermarket.tc-omsk.ru/cache/img/stRateably_235x145_0/upload_import_63404.jpg","page":"https://supermarket.tc-omsk.ru/glavnaya-stranitsa/ujutnyy-ugolok","author":"Supermarket TC-Omsk bakery catalogue","group":"tc-omsk-vatrushka","note":"Unwrapped finished open bun with fruit filling."},

    # Pirozhki.
    {"id":"web_pirozhok_konditer1","class_id":"pirozhok","title":"Пирожок печёный","url":"https://www.konditer1.ru/goods/577x547_pirozok_64e872c7eaae9.jpg","page":"https://www.konditer1.ru/","author":"Konditer1 bakery catalogue","group":"konditer1-pirozhok","note":"Single finished baked pirozhok, not packaged."},
    {"id":"web_pirozhok_gaskvas","class_id":"pirozhok","title":"Пирожок с начинкой","url":"https://gas-kvas.com/grafic/uploads/posts/2023-09/1695921834_gas-kvas-com-p-kartinki-pirozhok-30.jpg","page":"https://gas-kvas.com/","author":"Gas-Kvas recipe contributor; name not stated","group":"gas-kvas-pirozhok","note":"Finished baked pirozhok, loose on a plate."},

    # Poppy-seed buns and rolls.
    {"id":"web_poppy_tirhleb","class_id":"poppy","title":"Булочка с маком","url":"https://www.tirhleb.com/export/sites/THK/.galleries/pictures/Bulochka-S-makom.jpg","page":"https://www.tirhleb.com/","author":"TIRHLEB bakery catalogue","group":"tirhleb-poppy","note":"Finished poppy-seed bun, no package."},
    {"id":"web_poppy_ebdrups","class_id":"poppy","title":"Poppy seed bun","url":"https://ebdrupsbageri.mitbageri.dk/media/com_eshop/products/64.jpeg","page":"https://ebdrupsbageri.mitbageri.dk/","author":"Ebdrupps Bageri","group":"ebdrups-poppy","note":"Finished poppy-seed bun on a plain background."},
    {"id":"web_poppy_zakaz","class_id":"poppy","title":"Булочка с маком","url":"https://img3.zakaz.ua/545820fcbd89436c85553d42218e5ca8/1740119952-s1350x1350.jpg","page":"https://zakaz.ua/","author":"Zakaz bakery catalogue","group":"zakaz-poppy","note":"Finished poppy-seed pastry; no retail package visible."},
    {"id":"web_poppy_tilda1","class_id":"poppy","title":"Булочка с маком — витая выпечка","url":"https://static.tildacdn.com/tild3635-6632-4463-a634-353631653161/4S8A7574.jpg","page":"https://tildacdn.com/","author":"Bakery page using Tilda CDN; photographer not stated","group":"tilda-poppy-buns","note":"Finished poppy-seed bun with visible swirl, no package."},
    {"id":"web_poppy_tilda2","class_id":"poppy","title":"Булочка с маком — спиральная форма","url":"https://static.tildacdn.com/tild6664-6534-4539-a339-633135393434/__.jpg","page":"https://tildacdn.com/","author":"Bakery page using Tilda CDN; photographer not stated","group":"tilda-poppy-buns","note":"Finished poppy-seed swirl bun, no package."},
    {"id":"web_poppy_valentain","class_id":"poppy","title":"Булочка с маком","url":"https://valentain.ru/upload/images/products/510034_1.png","page":"https://valentain.ru/","author":"Valentain bakery catalogue","group":"valentain-poppy","note":"Finished poppy-seed pastry, standalone product."},

    # A few more plain product photographs.
    {"id":"web_baton_foodcity","class_id":"baton","title":"Батон — готовая буханка","url":"https://foodcity.ru/storage/products/38165/image/large_38165.jpg","page":"https://foodcity.ru/","author":"FoodCity product catalogue","group":"foodcity-baton","note":"Unwrapped baton loaf on a plain background."},
    {"id":"web_ciabatta_wolt","class_id":"ciabatta","title":"Ciabatta loaf","url":"https://imageproxy.wolt.com/assets/6915cda297dc9b47c0937ace","page":"https://wolt.com/","author":"Wolt restaurant catalogue","group":"wolt-ciabatta","note":"Finished ciabatta loaf; no retail packaging visible."},
    {"id":"web_croissant_moss","class_id":"croissant","title":"Butter croissant","url":"https://baeckerei-moss.de/app/uploads/2024/02/29-1024x1024.jpg","page":"https://baeckerei-moss.de/","author":"Bäckerei Moss","group":"baeckerei-moss-croissant","note":"Finished plain croissant from bakery photo; no packaging."},
    {"id":"web_sushka_tdpve","class_id":"sushka","title":"Сушка посольская","url":"https://tdpve.ru/assets/cache_image/sushki/%D0%A1%D1%83%D1%88%D0%BA%D0%B0%20%D0%9F%D0%BE%D1%81%D0%BE%D0%BB%D1%8C%D1%81%D0%BA%D0%B0%D1%8F_480x500_671.jpg","page":"https://tdpve.ru/","author":"TDPVE product catalogue","group":"tdpve-sushka","note":"Standalone sushka product photo; packaging not visible in preview."},
    # Additional reviewed photos for visually close and underrepresented classes.
    {"id":"web_plushka_edimdoma_viktoria","class_id":"plushka","title":"Плюшка Московская — домашняя выпечка","url":"https://e3.edimdoma.ru/data/recipe_steps/0063/5074/635074-ed4_wide.jpg?1581859468=","page":"https://www.edimdoma.ru/retsepty/55030-plyushka-moskovskaya","author":"Viktoria; EdimDoma recipe contributor","group":"edimdoma-plushka-viktoria-55030","note":"Heart-shaped Moscow sugar buns from a recipe specifically titled Moscow plushka; no retail packaging."},
    {"id":"web_plushka_edimdoma_galina","class_id":"plushka","title":"Плюшка Московская — сахарная булочка","url":"https://e3.edimdoma.ru/data/recipes/0013/5392/135392-ed4_big_wide.jpg?1759211214=","page":"https://www.edimdoma.ru/retsepty/135392-plyushka-moskovskaya","author":"Galina; EdimDoma recipe contributor","group":"edimdoma-plushka-galina-135392","note":"Moscow plushka buns with the characteristic folded heart form and sugar; no retail packaging."},
    {"id":"web_plushka_lenta","class_id":"plushka","title":"Плюшка Московская ЛЕНТА FRESH","url":"https://cdn.api.lenta.com/resample/webp/0x0/photo/197194/catalog-image/8da279b4-d5b4-48d2-8586-4f99f1fee170.png","page":"https://lenta.com/product/plyushka-moskovskaya-sp-rossiya-200g-197194/","author":"Lenta Fresh bakery catalogue","group":"lenta-plushka-197194","note":"Unwrapped Moscow plushka product photograph; the product page identifies the bun as a traditional sugar-sprinkled plushka."},
    {"id":"web_plushka_metro","class_id":"plushka","title":"Плюшка Московская Владимирский хлебокомбинат","url":"https://cdn.metro-cc.ru/ru/ru_pim_412953001001_01.png","page":"https://online.metro-cc.ru/products/plyushka-moskovskaya-vladimirskij-hlebokombinat-150g","author":"Vladimirsky Bread Factory; Metro product catalogue","group":"metro-plushka-vladimirsky-150g","note":"Unwrapped Moscow plushka product photograph from a bakery product page."},
    {"id":"web_darnitsky_sarapul","class_id":"darnitsky","title":"Дарницкий хлеб — Сарапульский хлебозавод","url":"https://sarapulhk.ru/images/catalog/tgassfg0xdwtu6m4vs44.jpg","page":"https://sarapulhk.ru/products/hleb-darnitskiy-91","author":"Sarapul Bread Factory","group":"sarapul-darnitsky-91","note":"Unwrapped Darnitsky rye-wheat loaf from the manufacturer's product page."},
    {"id":"web_darnitsky_borschandbeyond","class_id":"darnitsky","title":"Hlibprom Agrola Darnitsky Rye Bread","url":"https://borschandbeyond.com/cdn/shop/files/HLIBPROM-AGROLADarnitskyBread_450g.png?v=1753232591&width=1920","page":"https://borschandbeyond.com/products/hlibprom-agrola-darnitsky-bread-450g","author":"Borsch and Beyond product catalogue","group":"borschandbeyond-darnitsky-450g","note":"Unwrapped Darnitsky rye-wheat loaves on a plain background; the product page names the bread."},
    {"id":"web_darnitsky_edimdoma_daiquiri","class_id":"darnitsky","title":"Дарницкий хлеб на закваске","url":"https://e3.edimdoma.ru/data/recipes/0013/2899/132899-ed4_big_wide.jpg?1759212953=","page":"https://www.edimdoma.ru/retsepty/132899-darnitskiy-hleb-na-zakvaske","author":"daiquiri; EdimDoma recipe contributor","group":"edimdoma-darnitsky-daiquiri-132899","note":"Finished Darnitsky rye-wheat loaf from a recipe with rye and wheat flour; visible crumb and crust."},
    {"id":"web_borodinsky_lenta","class_id":"borodinsky","title":"Хлеб Трусовский Бородинский","url":"https://cdn.api.lenta.com/resample/webp/900x900/photo/521627/521627_3.png","page":"https://lenta.com/product/hleb-hz-trusovskijj-borodinskijj-bezdrozhzhevojj-rossiya-400g-521627/","author":"Lenta product catalogue; Trusovsky bakery","group":"lenta-borodinsky-trusovsky-521627","note":"Unwrapped Borodinsky loaf with characteristic coriander seeds on the crust."},
    {"id":"web_borodinsky_russianfoodusa","class_id":"borodinsky","title":"Borodinsky Bread 500 g","url":"https://www.russianfoodusa.com/images/T/xctmplx3nG9.webp","page":"https://www.russianfoodusa.com/Borodinsky-Bread-500g-17.63oz/","author":"RussianFoodUSA product catalogue","group":"russianfoodusa-borodinsky-500g","note":"Unwrapped Borodinsky rye loaves and cut crumb from a product page specifically naming Borodinsky bread."},
    {"id":"web_borodinsky_gastronom","class_id":"borodinsky","title":"Бородинский хлеб — буханка с кориандром","url":"https://images.gastronom.ru/XRvhg1_PrdjsSlD1Hr9vWl2fUTRerWRubSdAFr8MiwY/pr%3Aarticle-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzc0N2QwYWVhLWY2MzMtNGVkNS1iYTM3LTRhNDBmMjZlOWIxOS5qcGc.webp","page":"https://www.gastronom.ru/text/istoriya-borodinskogo-hleba-1019172","author":"Gastronom editorial","group":"gastronom-borodinsky-1019172","note":"Unwrapped dark Borodinsky loaf with a clear coriander-seed topping."},
    {"id":"web_borodinsky_varus","class_id":"borodinsky","title":"Riga Хліб Бородинівський житньо-пшеничний","url":"https://varus.ua/img/carousel/1140/1140/2628665/1?t=1758742078","page":"https://varus.ua/hlib-riga-hlib-borodinivskij-zhitno-pshenichnij-bezdrizhdzhovij-nariznij-300-g","author":"VARUS product catalogue; Riga Khlib","group":"varus-borodinsky-riga-2628665","note":"Unwrapped pre-sliced Borodinsky rye-wheat loaf; the product page confirms coriander and rye-wheat composition."},
    {"id":"web_baton_delikateska","class_id":"baton","title":"Батон нарезной Деликатеска","url":"https://storage.delikateska.ru/cache/0/3/e670ae81-7535-4a7e-b7ad-9d02cc957009.jpg/w400h400qq.jpg","page":"https://www.delikateska.ru/product/17143","author":"Delikateska product catalogue","group":"delikateska-baton-17143","note":"Unwrapped sliced white Russian baton with rounded ends and visible crumb."},
    {"id":"web_baton_shuba","class_id":"baton","title":"Батон нарезной — домашняя выпечка","url":"https://shuba.life/static/content/thumbs/1200x630/3/9c/hlytaq---c1999x1049x0sx102s-up--3a8333934e829df1cb0c9b555135e9c3.jpg","page":"https://shuba.life/recipes/972-z-rumyanoyu-skorinkoyu-yak-spekti-baton-vdoma","author":"SHUBA recipe editorial","group":"shuba-baton-972","note":"Unwrapped oval white baton with a cut face and slices; recipe page explicitly names baton."},
    {"id":"web_baton_dobryninski","class_id":"baton","title":"Батон нарезной Добрынинский","url":"https://dobryninski.ru/upload/iblock/2ea/8c8ijn8h1e7ryy5c2vebzbnnukc3o4yi.jpg","page":"https://dobryninski.ru/catalog/khleb_vypechka/khleb/baton-nareznoy-narezka-330-g/","author":"Dobryninski bakery product catalogue","group":"dobryninski-baton-330","note":"Unwrapped sliced baton photographed on a board; product page identifies it as baton."},
    {"id":"web_baton_afina","class_id":"baton","title":"Батон Серёдинский нарезной","url":"https://www.afina-market.ru/upload/iblock/891/k76qpfa0wh20a6rgqw1uftxh2ztk5mqz.jpeg","page":"https://www.afina-market.ru/catalog/khlebobulochnye_izdeliya/baton_seredinskiy_nareznoy_300g/","author":"Afina Market product catalogue","group":"afina-baton-seredinskiy-300","note":"Unwrapped white baton product photograph from a page explicitly naming the baton."},
    {"id":"web_toast_auntmillies","class_id":"toast","title":"White Pullman Toast Bread","url":"https://big.nyc3.digitaloceanspaces.com/aunt-millies/uploads/products/Brd-Loaf-Pullman-White-9518.jpg","page":"https://auntmilliesbakehouse.com/products/white-pullman-bread-1-2-12-22oz","author":"Aunt Millie's bakery product catalogue","group":"aunt-millies-pullman-white","note":"Unwrapped rectangular Pullman sandwich loaf; straight sides and fine white crumb."},
    {"id":"web_toast_breadgal","class_id":"toast","title":"White Artisan Pullman Loaf","url":"https://www.thebreadgal.com/cdn/shop/products/breadgaljuly1_1200x1200.jpg?v=1595344170","page":"https://www.thebreadgal.com/products/white-pullman-loaf","author":"The Bread Gal Bakery","group":"breadgal-white-pullman","note":"Unwrapped white Pullman loaf with square sandwich-bread form."},
    {"id":"web_toast_noyez","class_id":"toast","title":"White Panesco Toast Bread","url":"https://www.noyezsnacks.be/web/image/product.template/6460/image_1024?unique=3ab1856","page":"https://www.noyezsnacks.be/en/shop/8558-1008-toastbrood-wit-panesco-10-x-800-gr-6460","author":"Panesco; Noyez product catalogue","group":"noyez-panesco-toast-6460","note":"Unwrapped white toast loaf from a product page explicitly titled toast bread."},
    {"id":"web_toast_mandarin","class_id":"toast","title":"White Toast Square","url":"https://cdn.shopify.com/s/files/1/0048/0926/1125/products/Toast-Whitesquare_1200x1200.png?v=1592481657","page":"https://bangkok.mandarinorientalshop.com/products/white-toast-square","author":"Mandarin Oriental bakery shop","group":"mandarin-oriental-white-toast","note":"Unwrapped square white toast loaf with straight sides and uniform crumb."},
    {"id":"web_bublik_domashniy_sesame","class_id":"bublik","title":"Бублик з кунжутом — Домашній Хліб Поділля","url":"https://domhlibpodillia.com.ua/cdn/shop/products/103_1200x1200.png?v=1640545977","page":"https://domhlibpodillia.com.ua/products/copy-of-%D0%B1%D1%83%D0%B1%D0%BB%D0%B8%D0%BA-%D0%B7-%D0%BC%D0%B0%D0%BA%D0%BE%D0%BC","author":"Domashniy Khlib Podillia bakery","group":"domhlibpodillia-bublik","note":"Single unwrapped glossy Ukrainian bublik with sesame seeds."},
    {"id":"web_bublik_domashniy_poppy","class_id":"bublik","title":"Бублик з маком — Домашній Хліб Поділля","url":"https://domhlibpodillia.com.ua/cdn/shop/products/102_1200x1200.png?v=1640545926","page":"https://domhlibpodillia.com.ua/products/%D0%B1%D1%83%D0%B1%D0%BB%D0%B8%D0%BA","author":"Domashniy Khlib Podillia bakery","group":"domhlibpodillia-bublik","note":"Single unwrapped glossy Ukrainian bublik with poppy seeds."},
    {"id":"web_bublik_metro","class_id":"bublik","title":"Бублик Налпек с кунжутом","url":"https://cdn.metro-cc.ru/ru/ru_pim_242889001001_01.png","page":"https://online.metro-cc.ru/products/bublik-nalpek-s-kunzhutom-120g","author":"Metro product catalogue; Nalpek bakery","group":"metro-bublik-nalpek-120","note":"Single unwrapped large glossy bublik with sesame seeds."},
    {"id":"web_bublik_shanson","class_id":"bublik","title":"Бублик — традиционная выпечка","url":"https://www.shanson.org/sites/default/files/inline/images/bublik-komb.jpg","page":"https://www.shanson.org/articles/istoria-bublikov","author":"Shanson editorial","group":"shanson-bublik","note":"Traditional bublik photo from an article specifically about bubliki."},
    {"id":"web_bublik_bonfit","class_id":"bublik","title":"Бублик простой","url":"https://bonfit.ru/upload/iblock/e8e/e8e3553adc119f965a3c417cb914edd8.jpg","page":"https://bonfit.ru/kalorii/muka-i-muchnye-izdeliya/bubliki-i-sushki/kalorii-bubliki-prostye/","author":"Bonfit food reference catalogue","group":"bonfit-bublik","note":"Single plain glossy bublik photographed against a white background."},
    {"id":"web_bublik_willflyforfood","class_id":"bublik","title":"Ukrainian Bublik Bread Rolls","url":"https://www.willflyforfood.net/wp-content/uploads/2021/08/ukranian-food-bublik.jpg.webp","page":"https://www.willflyforfood.net/food-in-ukraine/","author":"Will Fly for Food editorial","group":"willflyforfood-bublik","note":"Two traditional Ukrainian bubliki with poppy and sesame seeds; no packaging."},
    {"id":"web_vatrushka_yandex","class_id":"vatrushka","title":"Ватрушки с творогом — Открытая кухня","url":"https://avatars.mds.yandex.net/get-vertis-journal/4469561/32d00695-9ff6-4327-93dd-08dc506d911b.jpg/1600x1600","page":"https://openkitchen.eda.yandex/article/dishes/recipes/vatrushki-s-tvorogom-poshagoviy-retsept","author":"Yandex OpenKitchen editorial","group":"yandex-openkitchen-vatrushka","note":"Several open Russian vatrushka buns with visible cottage-cheese centers."},
    {"id":"web_vatrushka_chainbaker","class_id":"vatrushka","title":"Vatrushka Sweet Russian Cottage Cheese Buns","url":"https://www.chainbaker.com/wp-content/uploads/2021/02/IMG_5708.jpg","page":"https://www.chainbaker.com/vatrushka-sweet-russian-cottage-cheese-bun-recipe/","author":"ChainBaker","group":"chainbaker-vatrushka","note":"Several round open vatrushka buns with visible cottage-cheese centers."},
    # Additional independent examples for classes without a clean holdout group.
    {"id":"web_saika_bonfit","class_id":"saika","title":"Сайка — Bonfit","url":"https://bonfit.ru/upload/iblock/490/4900a8e86a23441df7b0fcaec209aa46.jpg","page":"https://bonfit.ru/kalorii/muka-i-muchnye-izdeliya/bulochki/kalorii-sayka/","author":"Bonfit food reference catalogue","group":"bonfit-saika","note":"Unwrapped oval Russian saika bread from a page explicitly identifying the product as saika."},
    {"id":"web_saika_povar","class_id":"saika","title":"Хлеб «Сайка» — Povar.ru","url":"https://img.povar.ru/main-micro/49/1c/90/00/hleb_quotsaikaquot-577078.jpg","page":"https://povar.ru/recipes/hleb_saika-75283.html","author":"Povar.ru recipe contributor","group":"povar-saika-75283","note":"Finished saika wheat loaf from a recipe specifically titled saika bread."},
    {"id":"web_saika_foodru","class_id":"saika","title":"Хрустящая домашняя сайка — Food.ru","url":"https://cdn.food.ru/unsigned/fit/640/480/ce/0/czM6Ly9tZWRpYS9waWN0dXJlcy8yMDIyMDUyNC9ZUnVDNkQuanBlZw.webp","page":"https://food.ru/recipes/141725-khrustiashchaia-domashniaia-saika-1653434349","author":"Food.ru recipe contributor","group":"foodru-saika-141725","note":"Unwrapped traditional Russian saika wheat loaf; the recipe page explicitly identifies the bread."},
    {"id":"web_poppy_gastronom_lyalya","class_id":"poppy","title":"Булочки с маком — рецепт Ляли","url":"https://images.gastronom.ru/i4ksQ6MpaCokKM7T2FsaOZ49jiiXaP5Vy2Jq77p-pBg/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzRhY2U5NzViLWUyNDYtNDNkYS1iZjg1LWM5Zjk2NjEwOWQ3NC5qcGc.webp","page":"https://www.gastronom.ru/recipe/50554/bulochki-s-makom","author":"Lyalya; Gastronom recipe contributor","group":"gastronom-poppy-lyalya-50554","note":"Unwrapped spiral poppy-seed buns with visible dark filling; recipe explicitly names poppy buns."},
    {"id":"web_poppy_gastronom_glaze","class_id":"poppy","title":"Булочка с маком и белой глазурью","url":"https://images.gastronom.ru/dzm9uYdwlKoR1YUEGX-cMrzX-MNd4PS5wJbbG17z4y4/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzL2VkMTY5ZmFhLWE3YjctNGUzMi1hNjc3LTE3Y2VmOGZkNjk5Zi5qcGc.webp","page":"https://www.gastronom.ru/recipe/58517/bulochka-s-makom-i-beloj-glazuryu","author":"Gastronom editorial","group":"gastronom-poppy-glaze-58517","note":"Heart-shaped unwrapped poppy buns with visible poppy filling and white icing."},
    {"id":"web_poppy_megamarket","class_id":"poppy","title":"Булочка с маком — MegaMarket","url":"https://img3.zakaz.ua/545820fcbd89436c85553d42218e5ca8/1740119952-s1350x1350.jpg","page":"https://megamarket.zakaz.ua/uk/categories/own-buns-megamarket/flavor%3Dpoppy/","author":"MegaMarket product catalogue","group":"megamarket-poppy-bun","note":"Unwrapped poppy-seed spiral bun from a bakery product catalogue."},
    {"id":"web_sushka_foodru","class_id":"sushka","title":"Домашние сушки — Food.ru","url":"https://cdn.food.ru/unsigned/fit/640/480/ce/0/czM6Ly9tZWRpYS9waWN0dXJlcy8yMDIzMDMwOS80UDNrUm4uanBlZw.jpg","page":"https://food.ru/articles/7867-kak-sdelat-sushki-doma","author":"Elena Minina; Food.ru editorial","group":"foodru-sushki-7867","note":"Small, hard, dry Russian sushki rings in a bowl; clearly distinct from large bubliki."},
    {"id":"web_sushka_siberianhealth","class_id":"sushka","title":"Сушки — Siberian Health","url":"https://bbtr.siberianhealth.com/upload/iblock/7a9/shutterstock_2584569591.jpg","page":"https://ru.siberianhealth.com/ru/blogs/pitanie/soderzhanie-kaloriy-v-sushkakh/","author":"Siberian Health editorial","group":"siberianhealth-sushki","note":"Small plain Russian sushki rings, with individual rings and a bowl for scale."},
    {"id":"web_sushka_metro","class_id":"sushka","title":"ARO Сушки Малютка простые","url":"https://cdn.metro-cc.ru/ru/ru_pim_445759001001_03.png?format=jpg&height=460&maxheight=460&maxwidth=460&quality=90&width=460","page":"https://online.metro-cc.ru/products/aro-malyutka-prostaya-500g","author":"Metro product catalogue; ARO","group":"metro-aro-sushki-445759","note":"Unwrapped small plain sushki rings photographed on a plate; product page identifies the item as sushki."},
    {"id":"web_kulich_sidechef","class_id":"kulich","title":"Kulich Russian Easter Bread — SideChef","url":"https://www.sidechef.com/recipe/939294a9-3a08-4b40-8222-c7609f41995e.jpg?d=1408x1120","page":"https://www.sidechef.com/recipes/6361/kulich_russian_easter_bread/","author":"SideChef recipe contributor","group":"sidechef-kulich-6361","note":"Tall cylindrical Russian Easter kulich loaf from a recipe specifically named kulich."},
    {"id":"web_kulich_ch1ef","class_id":"kulich","title":"Кулич пасхальный — CH1EF","url":"https://api.ch1ef.ru/v1/images?q=90&url=69ce08321271d.png&w=1200","page":"https://ch1ef.ru/recipes/69ce08321271d","author":"CH1EF recipe contributor","group":"ch1ef-kulich-69ce083","note":"Unwrapped tall Easter kulich with characteristic cylindrical shape and icing."},
    {"id":"web_kulich_gastronom","class_id":"kulich","title":"Пасхальные куличи — Гастроном","url":"https://images.gastronom.ru/CLX3UhcOJXgcKrqtLmKjlcNfaf8Yrwi02mlE0CaUaYc/pr%3Aarticle-preview-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzL2YyYTc1OGM3LTE3YTItNGNiYy05MTBmLTE5NThiY2VmOTk5ZS5qcGc.webp","page":"https://www.gastronom.ru/group/pashalnye-kulichi-recepty-1486","author":"Gastronom editorial","group":"gastronom-kulich-easter","note":"Unwrapped Russian Easter kulich loaf with a tall festive shape; no retail packaging."},
    {"id":"web_kalach_koval","class_id":"kalach","title":"Калач — Ковальская пекарня","url":"https://www.kovalbakery.ru/upload/iblock/278/ucew5iq662x6coxn7srl0y2u0aksf5sl.jpg","page":"https://www.kovalbakery.ru/produktsiya/khleb","author":"Koval Bakery","group":"koval-bakery-kalach","note":"Traditional thick ring-shaped wheat kalach from a bakery product catalogue."},
    {"id":"web_kalach_mosreg","class_id":"kalach","title":"Русский калач с ручкой — Московская область","url":"https://welcome.mosreg.ru/cache/thumbs/thumb_1280__2007033305.jpg","page":"https://welcome.mosreg.ru/museums/vypecka-svoimi-rukami","author":"Welcome Mosreg editorial","group":"mosreg-kalach","note":"Traditional Russian kalach with its distinctive arched handle and thick rounded body."},
    {"id":"web_kalach_rskrf","class_id":"kalach","title":"Калач-каравай — Росконтроль","url":"https://rskrf.ru/upload/iblock/361/m8dd60pqeege6vamru2ld409oiizbxtv.jpg","page":"https://rskrf.ru/goods/kalach-karavay-sv/","author":"Roskontrol product reference","group":"rskrf-kalach-karavay","note":"Unwrapped golden wheat kalach from a product page identifying it as kalach."},
    # Additional source-diverse, unwrapped examples for underrepresented and confused classes.
    {"id":"web_plushka_swageda_2026","class_id":"plushka","title":"Плюшка Московская — SwagEda","url":"https://swageda.ru/api-images/storage/recipes/849fe2da4524b8fb529dbb8cd038f41b.webp","page":"https://swageda.ru/bulochki/plyushka-moskovskaya","author":"Valentina; SwagEda recipe contributor","group":"swageda-plyushka-moscow-2026","note":"Unwrapped Moscow sugar plushka buns; clearly visible folded heart/spiral shape."},
    {"id":"web_plushka_lesaffre_2021","class_id":"plushka","title":"Плюшка Московская — Lesaffre","url":"https://lesaffre.ru/wp-content/uploads/2021/04/Plyushka-Moskovskaya.jpg","page":"https://lesaffre.ru/baking-centertm/retsepturyi/plyushka-moskovskaya/","author":"Lesaffre bakery technology","group":"lesaffre-plyushka-2021","note":"Two unwrapped Moscow plushka examples showing layered folded dough and sugar crust."},
    {"id":"web_plushka_gastronom_56927","class_id":"plushka","title":"Московская плюшка по ГОСТу — Гастроном","url":"https://images.gastronom.ru/lK-Zx5uExw3uviBszmkMgc7tzwRYiAJDv0E2PuSmnzc/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzU2ZWIxOTA4LWMzY2ItNGE5OS1hZmI3LWMwOTBiMTgwMmE4NS5qcGc.webp","page":"https://www.gastronom.ru/recipe/56927/moskovskaya-plyushka-po-gostu","author":"Gastronom editorial","group":"gastronom-plyushka-56927","note":"Unwrapped Moscow plushka with the characteristic heart-shaped folded form and sugar crust."},
    {"id":"web_vatrushka_djurenko_2011","class_id":"vatrushka","title":"Ватрушки с творогом — Джуренко","url":"https://www.djurenko.com/wp-content/uploads/2011/08/vatrushki_15.jpg","page":"https://www.djurenko.com/cooking/vypechka/vatra.html","author":"Sergey Djurenko","group":"djurenko-vatrushka-2011","note":"Unwrapped round open vatrushka with raised rim and cottage-cheese filling."},
    {"id":"web_vatrushka_edimdoma_56070","class_id":"vatrushka","title":"Ватрушки с творогом — Едим Дома","url":"https://e3.edimdoma.ru/data/recipes/0005/6070/56070-ed4_big_wide.jpg?1759144157=","page":"https://www.edimdoma.ru/retsepty/56070-vatrushki-s-tvorogom","author":"Marina; EdimDoma recipe contributor","group":"edimdoma-vatrushka-56070","note":"Several unwrapped round vatrushka buns with open cottage-cheese centers."},
    {"id":"web_vatrushka_gastronom_38377","class_id":"vatrushka","title":"Домашние ватрушки с творогом — Гастроном","url":"https://images.gastronom.ru/RobLORpyU_89gE-hEyE6dOu9hqgIE_mKBXCzYDSgkRU/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzQ2YjUzNDMzLTMwYjUtNGYyNC1iOWY2LWNmNzJkZTBiMjZkYS5qcGc.webp","page":"https://www.gastronom.ru/recipe/38377/vatrushki-s-tvorogom","author":"Irina Pekarnikova; Gastronom recipe contributor","group":"gastronom-vatrushka-38377","note":"Unwrapped individual vatrushka pastries with a clear open curd center."},
    {"id":"web_vatrushka_sloosh_46906","class_id":"vatrushka","title":"Ватрушки с творогом — Sloosh","url":"https://www.sloosh.ru/upload/003/u383/9/5/vatrushki-s-tvorogom-images-big.jpg","page":"https://www.sloosh.ru/pages/46906-vatrushki-s-tvorogom.html","author":"Sloosh recipe contributor","group":"sloosh-vatrushka-46906","note":"Three unwrapped Russian vatrushka buns with visible cottage-cheese centers."},
    {"id":"web_pita_gastronom_48831","class_id":"pita","title":"Пита без дрожжей — Гастроном","url":"https://images.gastronom.ru/hCuIhSH0vfLa-AhdC_9JMDt3Ln-RwH2fL49dpFl3mxY/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzU4YjgyNjQwLWQ1YTYtNGI1MS1hZjRlLWUwMDg3NjdiZGRjNy5qcGc.webp","page":"https://www.gastronom.ru/recipe/48831/pita-bez-drozhzhej-na-skovorode-hlebnaya-lepeshka-s-karmashkom","author":"VanaFood; Gastronom recipe contributor","group":"gastronom-pita-48831","note":"Plain unwrapped pita breads stacked to show the puffed pocket structure."},
    {"id":"web_pita_krealikum_2018","class_id":"pita","title":"Хлеб с кармашком — Креаликум","url":"https://krealikum.ru/wp-media/archive/izuminka/14-03/dsc_9772.jpg","page":"https://krealikum.ru/articles/pity-hleb-s-karmashkom/","author":"Daria Ivko; Krealikum editorial","group":"krealikum-pita-2018","note":"Three plain, unwrapped puffed pita rounds on a baking tray."},
    {"id":"web_pita_servedfromscratch_2015","class_id":"pita","title":"Pita Bread from Scratch — Served From Scratch","url":"https://www.servedfromscratch.com/wp-content/uploads/2015/05/Pita-Bread-From-Scratch-3-1.jpg","page":"https://www.servedfromscratch.com/pita-bread-from-scratch/","author":"Served From Scratch editorial","group":"servedfromscratch-pita-2015","note":"Unwrapped pita pockets cut open to show the hollow interior and soft crumb."},
    {"id":"web_lavash_vkusnyashka_189","class_id":"lavash","title":"Армянский тонкий лаваш — Вкусняшка","url":"https://vkusnyashka.org/pic/mainphoto/b1736.jpg","page":"https://vkusnyashka.org/torty_vypechka/189/","author":"Olga; Vkusnyashka recipe contributor","group":"vkusnyashka-lavash-189","note":"Several plain, thin Armenian lavash sheets stacked without filling or packaging."},
    {"id":"web_lavash_liverecept_232","class_id":"lavash","title":"Тонкий армянский лаваш — LiveRecept","url":"https://liverecept.ru/uploads/recipe/232/l_tonkiy-armyanskiy-lavash2.jpg","page":"https://liverecept.ru/recipe/232/","author":"Natalya Likhanova; LiveRecept recipe contributor","group":"liverecept-lavash-232","note":"Unwrapped stack of thin Armenian lavash sheets with a soft, flexible texture."},
    {"id":"web_lavash_edimdoma_15463","class_id":"lavash","title":"Домашний лаваш — Едим Дома","url":"https://e3.edimdoma.ru/data/recipes/0001/5463/15463-ed4_big_wide.jpg?1468875348=","page":"https://www.edimdoma.ru/retsepty/15463-lavash","author":"EdimDoma recipe contributor","group":"edimdoma-lavash-15463","note":"Unwrapped thin lavash bread from a recipe page specifically titled lavash."},
    {"id":"web_baton_edimdoma_14165","class_id":"baton","title":"Батон пшеничный — Едим Дома","url":"https://e3.edimdoma.ru/data/recipes/0001/4165/14165-ed4_big_wide.jpg?1468890237=","page":"https://www.edimdoma.ru/retsepty/14165-baton-pshenichnyy","author":"Anzhelika; EdimDoma recipe contributor","group":"edimdoma-baton-14165","note":"Unwrapped elongated white wheat baton with characteristic diagonal scores."},
    {"id":"web_baton_edimdoma_152830","class_id":"baton","title":"Батон домашний — Едим Дома","url":"https://e3.edimdoma.ru/data/recipes/0015/2830/152830-ed4_big_wide.jpg?1759122292=","page":"https://www.edimdoma.ru/retsepty/152830-baton-domashniy","author":"alla_33; EdimDoma recipe contributor","group":"edimdoma-baton-152830","note":"Unwrapped sliced white baton showing its pale crumb and elongated loaf shape."},
    {"id":"web_baton_vkusvill_2026","class_id":"baton","title":"Батон Молодёжный — ВкусВилл","url":"https://vkusvill.ru/upload/setka-editor/9d1/dgxd09883wi5svqa0c7tqmo6ljvz0ne6/Baton_molodezhnyy_1.jpg","page":"https://vkusvill.ru/media/journal/chto-sotrudniki-vkusvill-pokupayut-chashche.html","author":"VkusVill editorial","group":"vkusvill-baton-youth","note":"Unwrapped sliced white baton photographed on a board; no retail packaging."},
    {"id":"web_ciabatta_practical_kitchen_394","class_id":"ciabatta","title":"Soft Baked Ciabatta — The Practical Kitchen","url":"https://thepracticalkitchen.com/wp-content/uploads/2023/04/fluffy-fast-ciabatta-bread-394.jpg","page":"https://thepracticalkitchen.com/soft-baked-ciabatta-bread/","author":"Rebecca Eisenberg; The Practical Kitchen","group":"practical-kitchen-ciabatta-2023","note":"Unwrapped flour-dusted ciabatta rolls with rustic rectangular shapes."},
    {"id":"web_ciabatta_kingarthur_5999","class_id":"ciabatta","title":"Rustic Italian Ciabatta — King Arthur Baking","url":"https://www.kingarthurbaking.com/sites/default/files/styles/featured_image_sm/public/recipe_legacy/5999-3-large.jpg?itok=Pgdi_H6b","page":"https://www.kingarthurbaking.com/recipes/rustic-italian-ciabatta-recipe","author":"PJ Hamel; King Arthur Baking","group":"kingarthur-rustic-ciabatta","note":"Rustic Italian ciabatta loaf from a recipe page specifically identifying the bread."},
    {"id":"web_ciabatta_pixabay_284345","class_id":"ciabatta","title":"Ciabatta Loaf — Pixabay","url":"https://cdn.pixabay.com/photo/2014/03/10/08/05/ciabatta-284345_1280.jpg","page":"https://pixabay.com/photos/ciabatta-loaf-pastries-284345/","author":"Josch13; Pixabay","group":"pixabay-ciabatta-284345","note":"Unwrapped sliced ciabatta loaf with open irregular crumb; Pixabay content license."},
    {"id":"web_brioche_catalantable_bertinet","class_id":"brioche","title":"Brioix de Llet — The Catalan Table","url":"https://gx7g13i8inbrvzbr.public.blob.vercel-storage.com/recipes/brioix-de-llet-recepta-de-richard-bertinet.png","page":"https://catalantable.app/ca/recipe/brioix-de-llet-recepta-de-richard-bertinet","author":"The Catalan Table editorial","group":"catalantable-brioche-bertinet","note":"Unwrapped milk brioche loaf with a glossy crust and visible soft crumb."},
    {"id":"web_brioche_pexels_33541425","class_id":"brioche","title":"Freshly Baked Brioche — Pexels","url":"https://images.pexels.com/photos/33541425/pexels-photo-33541425/free-photo-of-freshly-baked-brioche-bread-with-ingredients.jpeg?auto=compress&dpr=1&h=750&w=1260","page":"https://www.pexels.com/photo/freshly-baked-brioche-bread-with-ingredients-33541425/","author":"Andri Arbianto; Pexels","group":"pexels-brioche-33541425","note":"Unwrapped brioche loaf photographed with baking ingredients; Pexels free-license image."},
    {"id":"web_brioche_artesane_1001","class_id":"brioche","title":"Techniques de Brioches — Artesane","url":"https://media.artesane.com/media/cache/artesane_original/a5/23/7985306bbc0f31c76e0bb8dd33c4-0.jpeg","page":"https://www.artesane.com/fr/products/1001-techniques-de-brioches-faciles-maison","author":"Artesane editorial","group":"artesane-brioche-1001","note":"Unwrapped golden brioche loaf with a characteristic multi-lobed top."},
]


def fetch(url, referer):
    request = Request(url, headers={
        "User-Agent": USER_AGENT,
        "Referer": referer,
        "Accept": "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
    })
    for attempt in range(4):
        try:
            with urlopen(request, timeout=45) as response:
                data = response.read(MAX_BYTES + 1)
            if len(data) > MAX_BYTES:
                raise ValueError("image exceeds 24 MB")
            return data
        except HTTPError as exc:
            if exc.code not in (403, 408, 429, 500, 502, 503, 504) or attempt == 3:
                raise
            time.sleep(2 + attempt * 2)


def prepare(data):
    with Image.open(BytesIO(data)) as opened:
        image = ImageOps.exif_transpose(opened).convert("RGB")
        if min(image.size) < 180:
            raise ValueError(f"image too small: {image.size}")
        if image.width * image.height > 80_000_000:
            raise ValueError("image resolution exceeds 80 megapixels")
        dimensions = image.size
        image.thumbnail((MAX_EDGE, MAX_EDGE), Image.Resampling.LANCZOS)
        output = BytesIO()
        image.save(output, "JPEG", quality=91, optimize=True)
        return output.getvalue(), dimensions


def average_hash(data):
    with Image.open(BytesIO(data)) as opened:
        gray = ImageOps.exif_transpose(opened).convert("L").resize((8, 8), Image.Resampling.LANCZOS)
        pixels = list(gray.getdata())
    mean = sum(pixels) / len(pixels)
    return sum((1 << i) for i, pixel in enumerate(pixels) if pixel >= mean)


def load_existing_hashes():
    hashes = []
    for path in (DATASET / "photos").rglob("*"):
        if not path.is_file():
            continue
        try:
            with Image.open(path) as opened:
                gray = ImageOps.exif_transpose(opened).convert("L").resize((8, 8), Image.Resampling.LANCZOS)
                pixels = list(gray.getdata())
            mean = sum(pixels) / len(pixels)
            hashes.append(sum((1 << i) for i, pixel in enumerate(pixels) if pixel >= mean))
        except Exception:
            continue
    return hashes


def main():
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    existing_ids = {str(row.get("id")) for row in rows}
    existing_hashes = load_existing_hashes()
    seen_batch = []
    added, failed, duplicates = [], [], []
    new_by_class = defaultdict(list)
    report_items_by_id = {}
    report = json.loads(SOURCE_REPORT.read_text(encoding="utf-8")) if SOURCE_REPORT.exists() else {
        "purpose": "Private, non-commercial classroom demonstration only.",
        "rights_note": RIGHTS_NOTE,
        "sources": [],
        "summary": {},
    }
    known_source_ids = {str(item.get("id")) for item in report.get("sources", [])}

    for source in SOURCES:
        item = dict(source)
        report_items_by_id[source["id"]] = item
        item["rights_status"] = RIGHTS_STATUS
        item["rights_note"] = RIGHTS_NOTE
        item["image_path"] = None
        if source["id"] in existing_ids:
            item["status"] = "already present"
            if source["id"] not in known_source_ids:
                report["sources"].append(item)
            continue
        try:
            raw = fetch(source["url"], source["page"])
            digest = sha256(raw).hexdigest()
            jpeg, dimensions = prepare(raw)
            h = average_hash(jpeg)
            if any((h ^ old).bit_count() <= 2 for old in existing_hashes + seen_batch):
                duplicates.append(source["id"])
                item["status"] = "near-duplicate image; skipped"
                report["sources"].append(item)
                continue
            relative = f"dataset/photos/{source['class_id']}/{source['id']}.jpg"
            output = ROOT / relative
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_bytes(jpeg)
            row = {
                "id": source["id"],
                "category": source["class_id"],
                "title": source["title"],
                "source": source["page"],
                "image_source_url": source["url"],
                "author": source["author"],
                "group": source["group"],
                "license": RIGHTS_STATUS,
                "license_url": source["page"],
                "rights_note": RIGHTS_NOTE,
                "source_note": source["note"],
                "image": relative,
                "split": "pending_review" if source.get("metadata_only") else "train_extra",
            }
            rows.append(row)
            existing_ids.add(source["id"])
            if row["split"] == "train_extra":
                new_by_class[source["class_id"]].append(row)
            added.append({"id": source["id"], "category": source["class_id"], "sha256": digest, "split": row["split"]})
            seen_batch.append(h)
            item["image_path"] = relative
            item["original_dimensions"] = list(dimensions)
            item["sha256"] = digest
            item["status"] = ("downloaded from named recipe main-image metadata; visual review pending" if source.get("metadata_only") else "downloaded; visually pre-reviewed as unwrapped finished product")
            report["sources"].append(item)
            time.sleep(0.35)
        except Exception as exc:
            item["status"] = "download failed"
            item["error"] = str(exc)
            failed.append({"id": source["id"], "class_id": source["class_id"], "error": str(exc)})
            report["sources"].append(item)
            time.sleep(0.5)

    # Keep one independent source group as a fresh image-only holdout when enough
    # new, separately sourced photos are available. The remaining photos train the model.
    new_test_by_class = {}
    added_by_id = {item["id"]: item for item in added}
    for class_id, new_rows in new_by_class.items():
        groups = defaultdict(list)
        for row in new_rows:
            group = str(row.get("group") or row.get("author") or row["id"]).strip().casefold()
            groups[group].append(row)
        if len(new_rows) < 3 or len(groups) < 3:
            continue
        trainable_total = sum(
            1 for row in rows
            if row["category"] == class_id
            and row.get("image")
            and row["split"] in ("train", "train_extra")
        )
        heldout_group = min(groups, key=lambda group: (len(groups[group]), group))
        heldout_rows = groups[heldout_group]
        if trainable_total - len(heldout_rows) < 10:
            continue
        for row in heldout_rows:
            row["split"] = "new_test"
            report_items_by_id[row["id"]]["split"] = "new_test"
            added_by_id[row["id"]]["split"] = "new_test"
        new_test_by_class[class_id] = len(heldout_rows)

    if len(added) < 8:
        print(f"Warning: only {len(added)} new web photos downloaded; saving all valid additions.")

    MANIFEST_PATH.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    counts = Counter(item["category"] for item in added)
    report["summary"] = {
        "web_photos_added": len(added),
        "web_photos_failed": len(failed),
        "web_photos_skipped_as_duplicates": len(duplicates),
        "added_by_class": dict(counts),
        "new_test_by_class": new_test_by_class,
        "new_test_photos": sum(new_test_by_class.values()),
        "added_ids": [item["id"] for item in added],
        "added_splits": {item["id"]: item["split"] for item in added},
        "failed": failed,
        "duplicates": duplicates,
        "rights_status": RIGHTS_STATUS,
    }
    SOURCE_REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    REPORT_PATH.write_text(json.dumps(report["summary"], ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report["summary"], ensure_ascii=False))


if __name__ == "__main__":
    main()
