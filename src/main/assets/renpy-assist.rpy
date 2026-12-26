# Yuri VNSVault local dictionary hook. Original game files are not changed.
init 999 python:
    import json as lx_json
    try:
        lx_file = renpy.file("lx_dictionary.json")
        lx_dict = lx_json.loads(lx_file.read().decode("utf-8"))
        lx_file.close()
    except Exception:
        lx_dict = {}
    lx_previous_filter = config.say_menu_text_filter
    def lx_translation_filter(text):
        result = lx_dict.get(text, text)
        if lx_previous_filter:
            return lx_previous_filter(result)
        return result
    config.say_menu_text_filter = lx_translation_filter
