<?php
/** Die Streamingseite /stream/: eigene Vollbildseite ohne Kopf, Menü und Fuß des Themes. */
defined( 'ABSPATH' ) || exit;
?><!doctype html>
<html <?php language_attributes(); ?>>
<head>
<meta charset="<?php bloginfo( 'charset' ); ?>">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#ffffff">
<link rel="icon" type="image/svg+xml" href="<?php echo esc_url( plugins_url( 'assets/zeichen.svg', __FILE__ ) ); ?>">
<?php wp_head(); ?>
</head>
<body <?php body_class( 'obm-seite' ); ?>>
<?php
wp_body_open();
echo do_shortcode( '[oneberlin_player]' );
wp_footer();
?>
</body>
</html>
