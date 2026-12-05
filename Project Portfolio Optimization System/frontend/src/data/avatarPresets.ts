import dragonFruit from "../assets/avatars/01_dragon_fruit.png";
import boyBrownHair from "../assets/avatars/02_boy_brown_hair.png";
import girlPurpleHair from "../assets/avatars/03_girl_purple_hair.png";
import manBeard from "../assets/avatars/04_man_beard.png";
import womanEarrings from "../assets/avatars/05_woman_earrings.png";
import girlBrownHair from "../assets/avatars/06_girl_brown_hair.png";
import manGlasses from "../assets/avatars/07_man_glasses.png";
import manCharacter from "../assets/avatars/08_man_character.png";
import coconut from "../assets/avatars/09_coconut.png";
import carrot from "../assets/avatars/10_carrot.png";
import grapes from "../assets/avatars/11_grapes.png";
import redPepper from "../assets/avatars/12_red_pepper.png";
import greenApple from "../assets/avatars/13_green_apple.png";
import pear from "../assets/avatars/14_pear.png";
import pineapple from "../assets/avatars/15_pineapple.png";
import blondeGirl from "../assets/avatars/16_blonde_girl.png";

export const AVATAR_PRESETS = [
  { id: "01_dragon_fruit", label: "Питайя", src: dragonFruit },
  { id: "02_boy_brown_hair", label: "Мальчик", src: boyBrownHair },
  { id: "03_girl_purple_hair", label: "Девочка", src: girlPurpleHair },
  { id: "04_man_beard", label: "Борода", src: manBeard },
  { id: "05_woman_earrings", label: "Серьги", src: womanEarrings },
  { id: "06_girl_brown_hair", label: "Девушка", src: girlBrownHair },
  { id: "07_man_glasses", label: "Очки", src: manGlasses },
  { id: "08_man_character", label: "Мужчина", src: manCharacter },
  { id: "09_coconut", label: "Кокос", src: coconut },
  { id: "10_carrot", label: "Морковь", src: carrot },
  { id: "11_grapes", label: "Виноград", src: grapes },
  { id: "12_red_pepper", label: "Перец", src: redPepper },
  { id: "13_green_apple", label: "Яблоко", src: greenApple },
  { id: "14_pear", label: "Груша", src: pear },
  { id: "15_pineapple", label: "Ананас", src: pineapple },
  { id: "16_blonde_girl", label: "Блондинка", src: blondeGirl },
] as const;

export type AvatarPresetId = (typeof AVATAR_PRESETS)[number]["id"];

export function presetAvatarSrc(id: string | null | undefined): string | null {
  if (!id) return null;
  return AVATAR_PRESETS.find((item) => item.id === id)?.src ?? null;
}
