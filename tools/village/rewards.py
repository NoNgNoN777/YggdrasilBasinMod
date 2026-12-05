"""Rootbank rewards: the four loot tables, the guild banner item, the lore books and their text in both languages.

A village holds exactly these containers: the trade hall's chest, the chest of its one special building and two cargo
barrels in the warehouse. Homes never add to it, so a bigger village is not a richer one. (The borrowed vanilla houses
keep their own vanilla village chests.)
"""
import json

import templates

NAME = 'yggdrasil:chests/rootbank/'


def item(name, low=1, high=1, weight=1, functions=()):
    e = {'type': 'minecraft:item', 'name': name if ':' in name else 'minecraft:' + name, 'weight': weight}
    f = list(functions)
    if high > 1:
        f.insert(0, {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}})
    if f:
        e['functions'] = f
    return e


def pool(entries, rolls=1):
    return {'rolls': rolls, 'entries': entries}


def components(values):
    return {'function': 'minecraft:set_components', 'components': values}


def text(key, **style):
    """A text component as the 1.21.1 item components store it: JSON inside a string."""
    return json.dumps(dict({'translate': key}, **style), separators=(',', ':'))


def enchanted_book(low, high):
    return item('book', functions=[{'function': 'minecraft:enchant_with_levels', 'options': '#minecraft:on_random_loot',
                                    'levels': {'type': 'minecraft:uniform', 'min': low, 'max': high}}])


def guild_banner():
    return item(templates.BANNER_COLOUR + '_banner', functions=[components({
        'minecraft:banner_patterns': templates.BANNER,
        'minecraft:item_name': text('item.yggdrasil.rootbank_banner')})])


# key -> (title written on the book, author, pages in (English, Thai))
BOOKS = {
    'cargo': ('Cargo Ledger', 'Harbourmaster', [
        ('Sent across the basin this week: nine bundles of dark oak, four sacks of grain, one crate of books wrapped twice against the spray.',
         'สัปดาห์นี้ส่งข้ามแอ่ง: ไม้ดาร์กโอ๊กเก้ามัด ข้าวสี่กระสอบ หนังสือหนึ่งลังห่อสองชั้นกันละอองน้ำ'),
        ('The far landing paid in emeralds and iron. Keep the hall chest counted: it feeds the boats when the river runs low.',
         'ท่าฝั่งโน้นจ่ายเป็นมรกตกับเหล็ก นับหีบในศาลาให้ครบ ยามน้ำน้อยเรือทุกลำกินจากหีบนั้น')]),
    'seafall': ('Where the Sea Falls', 'A boat merchant', [
        ('East of some basins the sea itself pours over the rim. The first time I heard it I took it for a storm that never moved.',
         'บางแอ่ง ทะเลทั้งผืนเทลงมาทางขอบผา ครั้งแรกที่ได้ยิน ข้านึกว่าเป็นพายุที่ไม่ยอมเคลื่อน'),
        ('Do not row under the curtain. Moor in the plunge pool, walk the boardwalk, and look up. The rocks on the lip have not moved in my lifetime.',
         'อย่าพายเข้าใต้ม่านน้ำ จอดเรือในบ่อรับ เดินตามสะพานไม้แล้วแหงนดู โขดหินบนปากผายังไม่ขยับเลยตลอดชีวิตข้า')]),
    'roots': ('Under the Roots', 'The archivist', [
        ('The first families moored here because the great tree keeps the nights warm: its roots shine, and a boat can find home by them.',
         'ครอบครัวแรกจอดเรือที่นี่เพราะต้นไม้ใหญ่ทำให้กลางคืนอบอุ่น รากของมันเรืองแสง เรือจึงหาทางกลับบ้านได้'),
        ('We cut no living root. What falls across the creek we leave as a bridge, and what falls on the meadow we build with.',
         'เราไม่ตัดรากที่ยังมีชีวิต กิ่งที่หักพาดลำธารเราปล่อยไว้เป็นสะพาน กิ่งที่หล่นกลางทุ่งเราเอามาสร้างบ้าน')]),
}


def book(key):
    title, author, pages = BOOKS[key]
    return item('written_book', functions=[components({'minecraft:written_book_content': {
        'title': title, 'author': author,
        'pages': [{'raw': text('book.yggdrasil.%s.%d' % (key, i + 1))} for i in range(len(pages))]}})])


def tables():
    return {
        # Certain: supplies, one enchanted book and one guild banner to take home.
        'trade_hall': [
            pool([item('bread', 4, 8)]), pool([item('emerald', 4, 10)]), pool([item('iron_ingot', 3, 7)]),
            pool([enchanted_book(8, 20)]), pool([guild_banner()])],
        # The better chest: gold and emeralds, and about an even chance of one fine thing.
        'manor': [
            pool([item('emerald', 6, 14)]), pool([item('gold_ingot', 3, 7)]), pool([item('iron_ingot', 2, 5)]),
            pool([item('cooked_salmon', 3, 6)]),
            pool([item('diamond', 1, 3, weight=2), enchanted_book(30, 30),
                  item('diamond_pickaxe', functions=[{'function': 'minecraft:enchant_with_levels', 'options': '#minecraft:on_random_loot', 'levels': 12}]),
                  item('diamond_sword', functions=[{'function': 'minecraft:enchant_with_levels', 'options': '#minecraft:on_random_loot', 'levels': 12}]),
                  {'type': 'minecraft:empty', 'weight': 5}])],
        # The three lore books, an enchanted book and things for the road.
        'archive': [
            pool([book('cargo')]), pool([book('seafall')]), pool([book('roots')]), pool([enchanted_book(12, 25)]),
            pool([item('compass'), item('spyglass'), item('map', 1, 3), item('paper', 6, 14)], rolls=2)],
        # Common cargo, in the two warehouse barrels.
        'cargo': [
            pool([item('wheat', 3, 9, weight=4), item('dark_oak_log', 4, 12, weight=4), item('paper', 2, 8, weight=2),
                  item('leather', 1, 4, weight=2), item('string', 2, 6, weight=2), item('coal', 2, 6, weight=3),
                  item('bread', 1, 4, weight=3), item('cod', 2, 5, weight=2), item('emerald', 1, 2, weight=1)],
                 rolls={'type': 'minecraft:uniform', 'min': 3, 'max': 5})],
    }


def lang(index):
    """Translation entries; index 0 is English, 1 is Thai."""
    out = {'item.yggdrasil.rootbank_banner': ('Rootbank Boat Guild Banner', 'ธงสมาคมเรือ Rootbank')[index]}
    for key, (_, _, pages) in BOOKS.items():
        for i, page in enumerate(pages):
            out['book.yggdrasil.%s.%d' % (key, i + 1)] = page[index]
    return out
