## KitSort 1.3.2

- Fixed: auto sort sometimes started by itself without a new kit. A slot that changes again and again
  (Mending, servers refilling blocks) now counts only once, and swapping main hand and offhand (F) is ignored.
- Stacks of the same item now lie together:
  - fewer stacks than saved (e.g. 2 of 3 wind charges): the hotbar slot first, then the saved slot closest to it
  - more stacks than saved: the extra stacks go to the free slot closest to the others
  - several stacks of an item that is not in the layout: one goes into the hotbar, the others lie next to each other
    (more of them only go into the hotbar if no other item needs the room)
