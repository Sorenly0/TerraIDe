"""Open Food Facts product-front import is intentionally disabled.

The bakery classifier requires photos of the finished product itself. Product-front
photos frequently contain retail bags, wrappers and labels, so they are no longer
added to training automatically. Use Commons photos or manually reviewed sources.
"""
def main():
    print("Open Food Facts import disabled: retail packaging is not accepted as a training image.")


if __name__ == "__main__":
    main()
