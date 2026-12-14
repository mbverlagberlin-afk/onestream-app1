<?php
/**
 * Plugin Name: OneBerlin App-Schnittstelle
 * Description: Liefert der OneStream-App das laufende Programm mit Titel, Künstler, Album und Cover sowie den Sendeplan. Liest die Metadaten der Mediathek-Dateien, die auch Radio und Streaming nutzen.
 * Version: 1.0.0
 * Author: MB Verlag & Media Sounds – OneBerlin
 */
if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

function obapi_first_meta( $id, $pattern ) {
	$all = get_post_meta( $id );
	foreach ( $all as $k => $vals ) {
		if ( preg_match( $pattern, $k ) && isset( $vals[0] ) ) {
			$v = maybe_unserialize( $vals[0] );
			if ( is_scalar( $v ) && '' !== trim( (string) $v ) ) {
				return trim( (string) $v );
			}
		}
	}
	return '';
}

function obapi_term( $id, $needle ) {
	foreach ( get_object_taxonomies( 'attachment' ) as $tax ) {
		if ( false !== stripos( $tax, $needle ) ) {
			$t = wp_get_object_terms( $id, $tax, array( 'fields' => 'names' ) );
			if ( ! is_wp_error( $t ) && $t ) {
				return $t[0];
			}
		}
	}
	return '';
}

function obapi_cover_url( $v ) {
	if ( '' === $v ) {
		return '';
	}
	if ( ctype_digit( (string) $v ) ) {
		$u = wp_get_attachment_image_url( (int) $v, 'large' );
		return $u ? $u : '';
	}
	return preg_match( '#^https://#', $v ) ? $v : '';
}

/** Metadaten einer Audiodatei aus der Mediathek. */
function obapi_track( $id ) {
	$post = get_post( $id );
	if ( ! $post || 'attachment' !== $post->post_type ) {
		return array();
	}
	$id3 = wp_get_attachment_metadata( $id );
	$title = obapi_first_meta( $id, '/(^|_)(track_?)?(title|titel|song)(_|$)/i' );
	$artist = obapi_first_meta( $id, '/(artist|kuenstler|künstler|interpret)/i' );
	$album  = obapi_first_meta( $id, '/album/i' );
	$genre  = obapi_first_meta( $id, '/(genre)/i' );
	$cover  = obapi_first_meta( $id, '/(cover|artwork)/i' );
	if ( '' === $artist ) {
		$artist = obapi_term( $id, 'artist' ) ?: obapi_term( $id, 'kuenstler' );
	}
	if ( '' === $album ) {
		$album = obapi_term( $id, 'album' );
	}
	if ( '' === $genre ) {
		$genre = obapi_term( $id, 'genre' );
	}
	if ( '' === $title ) {
		$title = $post->post_title;
	}
	if ( '' === $artist && ! empty( $id3['artist'] ) ) {
		$artist = $id3['artist'];
	}
	if ( '' === $album && ! empty( $id3['album'] ) ) {
		$album = $id3['album'];
	}
	$url = obapi_cover_url( $cover );
	if ( '' === $url ) {
		$thumb = get_post_thumbnail_id( $id );
		if ( $thumb ) {
			$url = (string) wp_get_attachment_image_url( $thumb, 'large' );
		}
	}
	return array(
		'id'     => $id,
		'title'  => $title,
		'artist' => $artist,
		'album'  => $album,
		'genre'  => $genre,
		'cover'  => $url,
	);
}

function obapi_token_id( $src ) {
	if ( ! preg_match( '#/audio/([A-Za-z0-9_-]+)$#', (string) $src, $m ) ) {
		return 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	return $raw && preg_match( '/^(\d+)\./', $raw, $n ) ? (int) $n[1] : 0;
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/now', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$res  = rest_do_request( new WP_REST_Request( 'GET', '/oneradio/v1/now' ) );
			$data = $res->get_data();
			if ( ! is_array( $data ) ) {
				return new WP_REST_Response( array( 'show' => '', 'current' => null, 'next' => array() ), 200 );
			}
			$add = function ( $item ) {
				if ( ! is_array( $item ) ) {
					return $item;
				}
				$id = obapi_token_id( $item['src'] ?? '' );
				$item['meta'] = $id ? obapi_track( $id ) : new stdClass();
				return $item;
			};
			$data['current'] = isset( $data['current'] ) ? $add( $data['current'] ) : null;
			$data['next']    = array_map( $add, (array) ( $data['next'] ?? array() ) );
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/meta-debug', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$res  = rest_do_request( new WP_REST_Request( 'GET', '/oneradio/v1/now' ) );
			$data = $res->get_data();
			$id   = obapi_token_id( $data['current']['src'] ?? '' );
			$keys = $id ? array_keys( get_post_meta( $id ) ) : array();
			return array( 'id' => $id, 'meta_keys' => $keys, 'taxonomies' => get_object_taxonomies( 'attachment' ), 'track' => $id ? obapi_track( $id ) : null );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/discover', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			global $wpdb;
			$out = array( 'post_types' => array(), 'taxonomies' => array(), 'options' => array(), 'samples' => array() );
			foreach ( array( 'obs_track', 'obs_audiobook', 'obs_podcast' ) as $pt ) {
				$out['post_types'][ $pt ] = (int) wp_count_posts( $pt )->publish;
				$posts = get_posts( array( 'post_type' => $pt, 'posts_per_page' => 2, 'post_status' => 'publish' ) );
				foreach ( $posts as $p ) {
					$meta = array();
					foreach ( get_post_meta( $p->ID ) as $k => $v ) {
						$meta[ $k ] = mb_substr( (string) $v[0], 0, 200 );
					}
					$out['samples'][ $pt ][] = array( 'id' => $p->ID, 'title' => $p->post_title, 'parent' => $p->post_parent, 'meta' => $meta, 'tax' => get_object_taxonomies( $pt ) );
				}
			}
			foreach ( get_taxonomies( array(), 'names' ) as $t ) {
				if ( 0 === strpos( $t, 'obs' ) || false !== stripos( $t, 'album' ) || false !== stripos( $t, 'artist' ) ) {
					$out['taxonomies'][ $t ] = (int) wp_count_terms( array( 'taxonomy' => $t ) );
				}
			}
			$names = $wpdb->get_col( "SELECT option_name FROM {$wpdb->options} WHERE option_name LIKE 'obs\\_%' OR option_name LIKE 'oneradio%' OR option_name LIKE 'onestream%' OR option_name LIKE '%album%' LIMIT 80" );
			foreach ( $names as $n ) {
				$v = get_option( $n );
				$out['options'][ $n ] = ( false !== stripos( $n, 'album' ) ) ? mb_substr( wp_json_encode( $v ), 0, 1500 ) : gettype( $v );
			}
			return $out;
		},
	) );
} );
